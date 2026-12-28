# MIVQO Admin App

Separate native Android app for MIVQO store administration. It connects to the existing Supabase project and does not modify the three MIVQO websites.

## Workspaces
- **Admin Dashboard:** overview, products, add/edit/delete products, categories and sold-out controls.
- **Order Dashboard:** view orders, update order status, handle returns and open WhatsApp with a customer message.

## Authentication
Uses the existing Supabase email/password account and checks membership in `public.admins`. A refresh token is encrypted with an Android Keystore AES-GCM key so the user stays signed in after the first login. Logout clears the saved session.

## Supabase
Uses the existing MIVQO project URL and a public publishable key. Only a publishable key is included; never add a service-role key or database password to this app.

## Open in Android Studio
1. Clone this repository.
2. Open the repository root in Android Studio.
3. Use JDK 17 when prompted and allow Gradle sync.
4. Run the `app` configuration on a device/emulator (Android 8.0+).

## Notes
- The app uses existing tables and RLS policies; it does not run migrations or alter website code.
- Existing product image URLs are preserved when editing.
- Verify with an admin account before live order operations.
