# Moje Známky 1.8 – oprava klávesnice v predikci absence

- Po zaměření číselného pole se hlavní ScrollView automaticky posune tak, aby pole zůstalo nad klávesnicí.
- Pozice se znovu kontroluje během otevření klávesnice (okamžitě, po 220 ms, 480 ms a 750 ms), což pomáhá i při animaci klávesnice v Samsung One UI.
- Otevření klávesnice přes tapnutí a změna IME insets znovu vyvolá kontrolu viditelnosti.
- Zachovány jsou plus/minus, přímé zadávání, validace a průběžné ukládání hodnot.
- `versionName` zůstává 1.8; `versionCode` se zvyšuje na 15, aby šla instalace přes předchozí sestavení s kódem 14.

Plný Gradle build a fyzický test na zařízení je nutné ještě provést v Android Studiu.
