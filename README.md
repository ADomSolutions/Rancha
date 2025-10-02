# 🤖 Asistente Personal en Kotlin

[![Kotlin](https://img.shields.io/badge/Kotlin-1.9-blue?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Android](https://img.shields.io/badge/Android-App-green?logo=android&logoColor=white)](https://developer.android.com/)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](./LICENSE)

---

## 📖 Descripción

Este proyecto es un **asistente personal móvil** desarrollado en **Kotlin**.  
El asistente permite interactuar por voz o comandos simples para realizar tareas comunes en el celular:

- 🕒 Consultar la **hora actual**.  
- 📰 Escuchar las **últimas noticias**.  
- 📧 Enviar **emails**.  
- 💬 Enviar **mensajes de WhatsApp y SMS**.  

La idea es integrar la **voz del Asistente de Google** con la **inteligencia de ChatGPT**, sumando control de funciones del dispositivo desde una sola app.

---

## ✨ Funcionalidades

- Reconocimiento de voz para comandos.  
- Lectura en voz alta de la hora y noticias.  
- Envío de correos electrónicos con destinatario, asunto y cuerpo.  
- Envío de mensajes directos de WhatsApp a contactos.  
- Diseño pensado para **funcionar en segundo plano** como un mini asistente.  

---

## 🛠️ Tecnologías usadas

- **Kotlin** para el desarrollo en Android.  
- **Android SDK** (Intents, Services, Permissions).  
- **Google Voice API** para reconocimiento de voz.  
- **APIs externas** para leer noticias.  
- **Intents de Android** para enviar WhatsApp y correos.  

---

## 📦 Instalación

1. Clonar el repositorio:
   ```bash
   git clone https://github.com/tuusuario/asistente-kotlin.git
   cd asistente-kotlin
▶️ Uso

Abrir la app.

Activar el micrófono con el botón principal.

Decir un comando:

"¿Qué hora es?" → responde la hora actual.

"Leeme las noticias" → lee titulares de un feed.

"Mandá un WhatsApp a [Contacto]" → abre chat y envía mensaje.

"Mandá un mail a [Contacto]" → prepara correo y lo envía.

🚧 Próximos pasos

 Integrar recordatorios y alarmas.

 Acceso al calendario con creación de eventos.

 Soporte multilenguaje (es/en).

 Integrar lectura de mensajes entrantes.

 Mejorar la interfaz con Material Design 3.

📜 Licencia

Este proyecto está bajo licencia MIT.
Podés usarlo, modificarlo y adaptarlo libremente.

🗣️ Nota final

Este asistente fue creado como práctica de desarrollo móvil en Kotlin.
La idea es construir una base que se pueda extender con más servicios y convertirlo en un verdadero compañero digital en Android.
