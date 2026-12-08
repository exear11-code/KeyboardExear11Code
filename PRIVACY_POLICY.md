# Política de Privacidad — Keyboard exear11-code (Etapa 1)

- **Funcionamiento 100% local**: En la Etapa 1, la aplicación no solicita permiso de Internet (`android.permission.INTERNET`) ni envía datos a servidores externos.
- **Campos sensibles**: El servicio detecta campos de contraseña (`TYPE_TEXT_VARIATION_PASSWORD`, `TYPE_TEXT_VARIATION_WEB_PASSWORD`, `TYPE_TEXT_VARIATION_VISIBLE_PASSWORD`, `TYPE_NUMBER_VARIATION_PASSWORD`) y desactiva cualquier aprendizaje o procesamiento adicional en ellos.
- **Preferencias locales**: Las configuraciones de idioma, vibración, sonido y altura se guardan únicamente en el almacenamiento privado de la app en tu dispositivo (`SharedPreferences`).
