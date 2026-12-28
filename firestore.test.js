const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const SOFIA_UID = "sofia_uid_123";
const CAMILA_UID = "camila_uid_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot access profiles, trips, or contacts", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(SOFIA_UID).get());
  await assertFails(db.collection("users").doc(SOFIA_UID).collection("trips").get());
  await assertFails(db.collection("users").doc(SOFIA_UID).collection("emergency_contacts").get());
});

test("Owner can create and update UserProfile and reject cross-user access", async () => {
  const sofiaDb = testEnv.authenticatedContext(SOFIA_UID).firestore();
  const camilaDb = testEnv.authenticatedContext(CAMILA_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    sofiaDb.collection("users").doc(SOFIA_UID).set({
      userId: SOFIA_UID,
      displayName: "Sofía Morales",
      email: "sofia@example.com",
      phone: "",
      role: "passenger",
      verificationStatus: "unverified",
      documentType: "",
      verificationConfidence: 0,
      verificationSummary: "",
      genderConfirmed: false,
      safetyPin: "4829",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid verification update
  await assertSucceeds(
    sofiaDb.collection("users").doc(SOFIA_UID).update({
      verificationStatus: "verified",
      documentType: "INE",
      verificationConfidence: 96,
      verificationSummary: "Documento oficial y selfie verificados.",
      genderConfirmed: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field injection
  await assertFails(
    sofiaDb.collection("users").doc(SOFIA_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject cross-user read and write
  await assertFails(camilaDb.collection("users").doc(SOFIA_UID).get());
  await assertFails(
    camilaDb.collection("users").doc(SOFIA_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Owner can log immutable verification attempts", async () => {
  const sofiaDb = testEnv.authenticatedContext(SOFIA_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    sofiaDb.collection("users").doc(SOFIA_UID).collection("verification_attempts").doc("att_1").set({
      userId: SOFIA_UID,
      documentType: "INE",
      status: "verified",
      documentValid: true,
      faceMatchConfirmed: true,
      femaleIdentityConfirmed: true,
      confidenceScore: 95,
      extractedName: "Sofía Morales",
      notes: "Verificación biométrica exitosa.",
      checks: ["Documento legible", "Rostro coincidente"],
      createdAt: now,
    })
  );

  await assertSucceeds(
    sofiaDb.collection("users").doc(SOFIA_UID).collection("verification_attempts").get()
  );

  await assertFails(
    sofiaDb.collection("users").doc(SOFIA_UID).collection("verification_attempts").doc("att_1").update({
      confidenceScore: 100,
    })
  );
});

test("Trip terminal state locking allows rating but blocks status rollback", async () => {
  const sofiaDb = testEnv.authenticatedContext(SOFIA_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    sofiaDb.collection("users").doc(SOFIA_UID).collection("trips").doc("trip_1").set({
      userId: SOFIA_UID,
      pickup: "Av. Reforma 222",
      destination: "Parque México, Condesa",
      rideTier: "confort",
      driverName: "Valentina Cruz",
      vehicleInfo: "Nissan Versa Blanco",
      licensePlate: "SHR-482",
      fareAmount: 145.0,
      distanceKm: 4.8,
      durationMin: 16,
      paymentMethod: "tarjeta",
      status: "requested",
      safetyPin: "4829",
      rating: 0,
      tipAmount: 0.0,
      sosTriggered: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    sofiaDb.collection("users").doc(SOFIA_UID).collection("trips").doc("trip_1").update({
      status: "completed",
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Rating allowed after completion
  await assertSucceeds(
    sofiaDb.collection("users").doc(SOFIA_UID).collection("trips").doc("trip_1").update({
      rating: 5,
      tipAmount: 20.0,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Status rollback rejected
  await assertFails(
    sofiaDb.collection("users").doc(SOFIA_UID).collection("trips").doc("trip_1").update({
      status: "in_progress",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
