# SheRoad — Plantilla de Backend de Producción

> **Importante:** Estos archivos **no se ejecutan dentro de AI Studio** ni están desplegados todavía. Son una base segura y real para cuando quieras operar **SheRoad** comercialmente desde tu propia cuenta de **Firebase (Plan Blaze)**, **Stripe** y **Google Play Console**.

## Qué cubre esta plantilla
1. **Cobros reales seguros (`createRidePaymentIntent` y `stripeWebhook`)**
   - El monto del viaje se valida **en el servidor** leyendo el documento real de `dispatch_rides/{rideId}` en Firestore (nunca se confía en un precio enviado desde el celular).
   - Las claves secretas (`STRIPE_SECRET_KEY`, `STRIPE_WEBHOOK_SECRET`) viven únicamente en **Firebase Secrets Manager** (nunca dentro del APK).
2. **Notificaciones push con la app cerrada (`notifyRideStatusChange`)**
   - Escucha cambios en `dispatch_rides/{rideId}` y envía notificaciones push por **Firebase Cloud Messaging (FCM)** cuando se publica, acepta o actualiza un viaje.
   - Requiere guardar el token FCM de cada usuaria en `users/{uid}/devices/{token}` y agregar `firebase-messaging` en Android Studio cuando habilites FCM en Firebase Console.

## Lo que debes configurar fuera de AI Studio
1. **Plan Firebase Blaze:** necesario para ejecutar Cloud Functions y llamadas externas de pago.
2. **Cuenta comercial (Stripe o Mercado Pago):** completar verificación fiscal/KYC de tu empresa y registrar tus secretos en Firebase Functions:
   ```bash
   firebase functions:secrets:set STRIPE_SECRET_KEY
   firebase functions:secrets:set STRIPE_WEBHOOK_SECRET
   ```
3. **Ubicación en segundo plano (opcional en Google Play):**
   - Esta versión de AI Studio usa únicamente ubicación **en primer plano** para cumplir políticas de Google Play.
   - Si en producción necesitas rastreo con pantalla apagada, deberás agregar `ACCESS_BACKGROUND_LOCATION` y un `ForegroundService` de tipo `location` en Android Studio, además de grabar el video y llenar la declaración especial de Google Play Console.
4. **Operación comercial y legal (fuera del código):**
   - Contratos de servicio, términos y condiciones, pólizas de seguro de pasajeros/vehículos.
   - Facturación fiscal (por ejemplo CFDI en México).
   - Proceso humano de validación de licencias/antecedentes y línea o centro de atención 24/7 para emergencias SOS.
