# Smart Room Mobile Web App

Open `index.html` on a phone or computer.

## Demo mode

Demo mode is clearly labelled as simulated. Use the scenario buttons and sliders to present the project without hardware.

## ESP32 device mode

1. Upload the Smart Room firmware to the ESP32.
2. Connect the phone and ESP32 to the same Wi-Fi network, or connect the phone to the ESP32 setup access point.
3. In the app, select **ESP32 Device**.
4. Enter the ESP32 address, for example `192.168.4.1` or `smartroom.local`.
5. Tap **Connect**.
6. Use the Light and Fan **ON / OFF / AUTO** buttons.

The app uses these ESP32 endpoints:

- `GET /api/status`
- `POST /api/control`
- `POST /api/settings`
- `GET /api/events`

## Add to home screen

When the folder is served over HTTPS or localhost, the included web app manifest and service worker allow installation/add-to-home-screen in supporting browsers. The ESP32 dashboard itself also includes mobile app metadata and can be added to the home screen from the phone browser.

Important: an HTTPS-hosted copy of this app may be blocked by the browser from calling the ESP32's local HTTP address (mixed content). For real device control, use the Android app, open this app from a local HTTP server/file, or open the ESP32 dashboard directly on the same network.
