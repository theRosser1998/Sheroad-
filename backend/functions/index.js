"use strict";

const { onCall, onRequest, HttpsError } = require("firebase-functions/v2/https");
const { onDocumentWritten } = require("firebase-functions/v2/firestore");
const { defineSecret } = require("firebase-functions/params");
const admin = require("firebase-admin");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const Stripe = require("stripe");

const FIRESTORE_DB_ID = "ai-studio-android-sheroad-2702fd7b-1d95-40fd-a8b2-e09939fa2316";
const STRIPE_SECRET_KEY = defineSecret("STRIPE_SECRET_KEY");
const STRIPE_WEBHOOK_SECRET = defineSecret("STRIPE_WEBHOOK_SECRET");

admin.initializeApp();
const db = getFirestore(FIRESTORE_DB_ID);

/**
 * Crea un PaymentIntent en Stripe validando el monto REAL del viaje en Firestore.
 * Requiere sesión autenticada y ser la pasajera dueña del viaje.
 */
exports.createRidePaymentIntent = onCall(
  { secrets: [STRIPE_SECRET_KEY], cors: false },
  async (request) => {
    if (!request.auth || !request.auth.uid) {
      throw new HttpsError("unauthenticated", "Debes iniciar sesión para pagar un viaje.");
    }
    const rideId = typeof request.data?.rideId === "string" ? request.data.rideId.trim() : "";
    if (!/^[a-zA-Z0-9_-]{1,128}$/.test(rideId)) {
      throw new HttpsError("invalid-argument", "Identificador de viaje no válido.");
    }

    const rideSnap = await db.collection("dispatch_rides").doc(rideId).get();
    if (!rideSnap.exists) {
      throw new HttpsError("not-found", "No se encontró el viaje solicitado.");
    }
    const ride = rideSnap.data() || {};
    if (ride.passengerUid !== request.auth.uid) {
      throw new HttpsError("permission-denied", "Solo la pasajera puede iniciar el pago de su viaje.");
    }

    const fareMxn = Number(ride.fareAmount);
    if (!Number.isFinite(fareMxn) || fareMxn <= 0 || fareMxn > 50000) {
      throw new HttpsError("failed-precondition", "El monto del viaje no es válido para cobro.");
    }
    const amountCents = Math.round(fareMxn * 100);

    const stripe = new Stripe(STRIPE_SECRET_KEY.value());
    const paymentIntent = await stripe.paymentIntents.create({
      amount: amountCents,
      currency: "mxn",
      metadata: {
        rideId,
        passengerUid: request.auth.uid,
      },
      automatic_payment_methods: { enabled: true },
    });

    await rideSnap.ref.update({
      paymentIntentId: paymentIntent.id,
      paymentStatus: "pending",
      updatedAt: FieldValue.serverTimestamp(),
    });

    return {
      clientSecret: paymentIntent.client_secret,
      amountMxn: fareMxn,
      currency: "mxn",
    };
  }
);

/**
 * Webhook verificado de Stripe para confirmar cobros únicamente desde el servidor.
 */
exports.stripeWebhook = onRequest(
  { secrets: [STRIPE_SECRET_KEY, STRIPE_WEBHOOK_SECRET] },
  async (req, res) => {
    if (req.method !== "POST") {
      res.status(405).send("Method Not Allowed");
      return;
    }
    const signature = req.headers["stripe-signature"];
    if (!signature) {
      res.status(400).send("Missing Stripe signature");
      return;
    }

    const stripe = new Stripe(STRIPE_SECRET_KEY.value());
    let event;
    try {
      event = stripe.webhooks.constructEvent(
        req.rawBody,
        signature,
        STRIPE_WEBHOOK_SECRET.value()
      );
    } catch (err) {
      res.status(400).send(`Webhook Error: ${err.message}`);
      return;
    }

    const obj = event.data?.object;
    const rideId = obj?.metadata?.rideId;
    if (typeof rideId === "string" && /^[a-zA-Z0-9_-]{1,128}$/.test(rideId)) {
      if (event.type === "payment_intent.succeeded") {
        await db.collection("dispatch_rides").doc(rideId).set(
          {
            paymentStatus: "paid",
            updatedAt: FieldValue.serverTimestamp(),
          },
          { merge: true }
        );
      } else if (event.type === "payment_intent.payment_failed") {
        await db.collection("dispatch_rides").doc(rideId).set(
          {
            paymentStatus: "failed",
            updatedAt: FieldValue.serverTimestamp(),
          },
          { merge: true }
        );
      }
    }

    res.status(200).json({ received: true });
  }
);

/**
 * Envía notificación push por FCM cuando cambia el estado de un viaje.
 * Requiere tokens guardados en users/{uid}/devices/{token}.
 */
exports.notifyRideStatusChange = onDocumentWritten(
  {
    document: "dispatch_rides/{rideId}",
    database: FIRESTORE_DB_ID,
  },
  async (event) => {
    const before = event.data?.before?.data() || {};
    const after = event.data?.after?.data();
    if (!after || before.status === after.status) return;

    const statusCopy = {
      accepted: { title: "Conductora asignada", body: "Tu conductora SheRoad aceptó tu viaje." },
      arriving: { title: "Conductora cerca", body: "Tu conductora está llegando al punto de encuentro." },
      in_progress: { title: "Viaje iniciado", body: "Tu recorrido SheRoad está en curso." },
      completed: { title: "Viaje finalizado", body: "Gracias por viajar segura con SheRoad." },
      cancelled: { title: "Viaje cancelado", body: "El viaje fue cancelado." },
    };

    const notice = statusCopy[after.status];
    const targetUid = after.passengerUid;
    if (!notice || typeof targetUid !== "string" || !targetUid) return;

    const devicesSnap = await db.collection("users").doc(targetUid).collection("devices").get();
    const tokens = devicesSnap.docs.map((d) => d.id).filter(Boolean);
    if (tokens.length === 0) return;

    await admin.messaging().sendEachForMulticast({
      tokens,
      notification: notice,
      data: {
        rideId: event.params.rideId,
        status: String(after.status || ""),
      },
    });
  }
);
