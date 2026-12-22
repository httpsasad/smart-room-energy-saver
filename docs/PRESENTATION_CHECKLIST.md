# Smart Room Energy Saver — Physical Presentation Checklist

Muhammad, ye us din ke liye hai jab ma'am ko **physical project present/check** karwana hai. Purani demo script mein closing line thi ke hardware next phase mein banega — physical demo par wo line **mat bolna**. Neeche wali corrected closing use karna.

## 1) Shopping tick list (complete fan wala version)

- [ ] ESP32 DevKit V1 ×1
- [ ] HC-SR501 PIR sensor ×1
- [ ] LDR (GL5528) ×2 — ek spare
- [ ] 10kΩ resistor ×3
- [ ] White LED 5mm ×2–3
- [ ] 220Ω resistor ×2
- [ ] 100Ω resistor ×1
- [ ] Breadboard 830 points ×1
- [ ] Jumper wires: Male-to-Male + Male-to-Female, ek ek pack
- [ ] Data wali USB cable (ESP32 ke port ke mutabiq)
- [ ] 5V charger/power bank, kam az kam 1A; fan ke liye 5V 2A behtar
- [ ] DHT22 ×1 (budget kam ho to DHT11)
- [ ] Chhota 5V DC fan ×1
- [ ] IRLZ44N MOSFET ya MOSFET driver module ×1
- [ ] 1N4007 diode ×1
- [ ] Cardboard/foam board, glue, tape — room model ke liye
- [ ] Electrical tape + chhota screwdriver

**Mat lena:** relay ya 220V bulb. Demo sirf LED + 5V fan par, safe low-voltage.

Estimated total: **Rs. 2,300–4,900** (shop ke hisaab se farq ho sakta hai).

## 2) Ghar par pehle ye test lazmi karna

Presentation se pehle wali raat, poora setup aik dafa chala kar dekho:

- [ ] Arduino IDE mein sahi ESP32 board + port select karke firmware upload ho gaya
- [ ] Serial Monitor mein IP ya `SmartRoom-Setup-XXXX` access point aur us ka password nazar aya — password note kar liya
- [ ] Phone se ESP32 se connect ho gaya: access point mode mein address `192.168.4.1`, ghar ke Wi-Fi par Serial Monitor wala IP ya `smartroom.local`
- [ ] Android APK phone mein install ho gaya aur **Demo mode** chal gaya
- [ ] App ke **Device mode** mein ESP32 ka address daal kar Light/Fan ON, OFF, AUTO teeno test ho gaye
- [ ] Andhere mein haath hilanay se LED ON hua
- [ ] LDR par torch/mobile flash marne se LED OFF hua (daylight sufficient)
- [ ] No-motion timeout presentation ke liye chhota set kar diya, masalan **30–60 seconds**, taake ma'am ko 2 minute wait na karna paray. Default 120 seconds hai.
- [ ] Fan MOSFET se chal raha hai, GPIO se direct nahi; fan start honay par ESP32 reset nahi hota
- [ ] Saari wires tape/model par fix hain, safar mein nikalnay wali nahi
- [ ] Spare LED, resistors aur jumper wires bag mein rakh liye
- [ ] Laptop mein code, simulator aur GitHub repo offline/backup ke tor par ready hain
- [ ] Proposal/report ki printed copy bag mein hai

## 3) Presentation se 10 minute pehle

1. ESP32 ko power do aur **PIR ko 15 seconds warm-up** honay do — is doran motion ignore hota hai, ghabrana nahi.
2. Phone ko ESP32 ke Wi-Fi/access point se connect karo.
3. App kholo, **Device mode** select karo, address check karo (`192.168.4.1` agar access point mode hai).
4. Light aur Fan ko **AUTO** par rakho.
5. LDR ko haath se dhak kar aur phir torch maar kar aik quick test kar lo.
6. Simulator/Demo mode bhi background mein ready rakho — ye tumhara backup hai.

## 4) Ma'am ke samnay demo sequence (2 minute)

**Pehle bolo:**
> "Assalam-o-Alaikum Ma'am. Our project is Smart Room Energy Saver. Lights and fans often remain on when nobody is present, or when enough daylight is already available. Our system controls them automatically using an ESP32, a PIR motion sensor, and an LDR brightness sensor."

**Step 1 — Andhera + movement:** LDR dhako, PIR ke samnay haath hilao. LED ON hoga.
> "The room is occupied and dim, so the light turns on automatically."

**Step 2 — Daylight:** LDR par torch/flash maro. LED OFF hoga.
> "Now sufficient daylight is available, so even though a person is present, the light stays off and energy is saved."

**Step 3 — Mobile control:** Phone app dikhao, Fan ya Light ko app se ON phir AUTO karo.
> "The same system can also be controlled from a mobile app — Light and Fan ON, OFF, or AUTO — along with live occupancy, brightness, and temperature status."

**Step 4 — Room empty:** Haath hilana band karo aur timeout ka wait karo (is liye timeout chhota rakha tha).
> "When no movement is detected for the selected timeout, the room is treated as empty and the outputs switch off."

**Corrected closing (ye bolna hai):**
> "Ma'am, this is our working low-voltage prototype: ESP32 firmware, PIR and LDR sensing, automatic light and fan control, a web dashboard, a mobile web app, and an Android app. The complete project, with wiring guide and screenshots, is also available on GitHub. Thank you, Ma'am."

## 5) Agar kuch fail ho jaye — ghabrana nahi

| Masla | Foran ye karo |
|---|---|
| App connect nahi ho rahi | Phone aur ESP32 same Wi-Fi par hain? Access point mode mein address `192.168.4.1` hai. Mobile data band karke dobara try karo. |
| LED ON nahi ho raha | PIR warm-up (15 sec) poora honay do, phir haath hilao. LDR ko achi tarah dhako. LED ki polarity aur 220Ω resistor check karo. |
| LED band nahi ho raha | LDR par tez torch maro. Agar brightness ulta behave karay to wiring divider ulta hai — ghar par pehle test is liye lazmi hai. |
| Fan nahi chal raha | Fan ki alag 5V supply, MOSFET aur common ground check karo. Fan GPIO se direct kabhi nahi chalega. |
| ESP32 reset ho raha hai | Fan ke liye alag 5V 2A supply use karo, grounds common rakho. |
| Hardware bilkul jawab de jaye | App ke **Demo mode** ya simulator par switch kar jao aur bolo: "Ma'am, I will show the same control logic in demo mode." Logic, scenarios aur mobile control waisay hi dikh jayenge. |

## 6) Ma'am ke possible sawal — short jawab

- **PIR still person ko detect karega?** "PIR movement detect karta hai, perfect presence nahi. Is liye no-motion timeout rakha hai; future mein mmWave sensor add kar sakte hain."
- **Energy measured hai?** "Abhi estimate hai — load wattage aur ON-time se. Real measurement ke liye current sensor lagega."
- **Real 220V bulb kyun nahi?** "Safety ke liye prototype low-voltage LED aur 5V fan par hai. Real version mein certified relay hardware lagega."
- **Mobile se control kaisay?** "Phone ESP32 ke same local Wi-Fi par connect hota hai; app Light/Fan ON, OFF, AUTO, status aur settings deti hai."
