# Fikir: 3D telefon vitrini (sonraya)

Durum: beklemede. Şimdilik mevcut tek telefonlu vitrinle devam ediliyor.

## Nereden çıktı

Blazing Energy (YouTube'daki prompt) ve onun referansı Ciao Energy: ortada parlak bir
ürün, yanlarda derinlikte dönen diğerleri, kaydırınca ataletle ortaya oturma, tat
değişince Codrops "radial noise" geçişiyle arka planın o tadın rengine dönmesi, ortadakine
dokununca büyük ürün + solda metin + sağda dikey fayda seçenekleri, seçenek değişince aynı
ürünün dönmesi, kapatınca aynı ürüne geri dönüş.

## ScreenPulse uyarlaması

- Kutular yerine kişinin kendi telefonunun 3D modelinden 5 tane.
- Her telefon bir "dünya" (tat yerine):
  - Ekran Süresi: mavi `#5b8cff`
  - Pil: yeşil `#37d98b`
  - Şarj Döngüsü: amber `#ffb547`
  - Uygulamalar: mor `#a57cff`
  - Gece Medya: camgöbeği `#2fd6e0`
- Ortadakine dokununca detay: başlık + açıklama + 4 seçenek (ör. Pil: Seviye, Sağlık,
  Sıcaklık, Gerilim); seçenek değişince aynı telefon hafifçe döner, ekranı o bilgiyi
  gösterir. Arka yüz hiç gösterilmez (kullanıcı istemedi).
- Geçiş dili: Kan Haritası'ndaki SceneDirector ile aynı aile (Codrops radial noise).

## Prototip

- `vitrin-prototip.html` (bu klasörde; tarayıcıda açılır, three.js r128 cdnjs'ten yüklenir)
- Yayımlanmış hali: https://claude.ai/artifact/34XiMC7E5XBaqPpRE69yV8
- Üç tarz:
  - A · Yay: Ciao'ya en yakın, kavisli dizilim
  - B · Derinlik: kapak akışı
  - C · Yörünge: daire, yukarıdan bakış
- Değerler örnek; telefon basitleştirilmiş model.

## Uygulamaya taşırken dikkat

- Pil uygulaması kendisi pil yememeli: sahne yalnızca ekrandayken ve hareket varken
  çizilsin, dururken dursun.
- 5 telefon açılışı yavaşlatabilir: önceden yükleme (şu anki vitrin gibi) şart.
- Ana sayfanın üst yarısı yenilenir; geri kalan ekranlar aynı kalır.
- Ciao Energy / Blazing Energy siteleri bu ortamdan açılamadı (ağ izni). Taşımadan önce
  ya ortamın Network access ayarına `www.ciaoenergy.com` ve `blazing-energy.netlify.app`
  eklenmeli ya da ekran kaydı alınmalı.
