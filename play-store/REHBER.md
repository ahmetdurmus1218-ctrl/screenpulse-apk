# ScreenPulse – Play Console adım adım

Hesap doğrulanınca bu sırayla git. Hepsi https://play.google.com/console adresinde.

---

## 1. Uygulamayı oluştur
**Tüm uygulamalar → Uygulama oluştur**
- Uygulama adı: `ScreenPulse: Screen & Battery`
- Paket adı: `com.teknoweb.screenpulse`
- Varsayılan dil: **İngilizce (ABD) – en-US** (listede olmayan ülkelerde bu görünür)
- Uygulama veya oyun: **Uygulama**
- Ücretsiz veya ücretli: **Ücretsiz**
- Üç beyan kutusunu da işaretle (politikalar, Play Uygulama İmzalama, ABD ihracat yasaları) → **Uygulama oluştur**

---

## 2. Uygulama içeriği
Sol menü: **Politika ve programlar → Uygulama içeriği**. Her birine "Başlat" deyip şunları seç:

| Bölüm | Cevap |
|---|---|
| **Gizlilik politikası** | `https://ahmetdurmus1218-ctrl.github.io/teknoweb/screenpulse/privacy/` |
| **Uygulama erişimi** | "Tüm işlevler özel erişim olmadan kullanılabilir" |
| **Reklamlar** | "Hayır, uygulamamda reklam yok" |
| **İçerik derecelendirmesi** | E-posta: `e.teknoweb@gmail.com` · Kategori: **"Diğer tüm uygulama türleri"** · Tüm sorulara **Hayır** (şiddet, cinsellik, küfür, uyuşturucu, kumar, kullanıcılar arası iletişim, kullanıcı içeriği, konum paylaşımı, dijital satın alma, web tarayıcısı) → Kaydet → Gönder |
| **Hedef kitle** | Yaş grubu: sadece **18 ve üzeri** · "Uygulama çocukların ilgisini çekebilir mi?" → **Hayır** |
| **Haber uygulaması** | **Hayır** |
| **Veri güvenliği** | "Uygulamanız gerekli kullanıcı verisi türlerinden herhangi birini topluyor veya paylaşıyor mu?" → **Hayır** → İleri → Gönder |
| **Resmi kurum uygulaması** | **Hayır** |
| **Finansal özellikler** | "Uygulamam finansal özellik içermiyor" |
| **Sağlık** | "Uygulamamda sağlık özelliği yok" |
| **Reklam kimliği** | "Uygulamanız reklam kimliği kullanıyor mu?" → **Hayır** |

### Ön plan hizmeti izinleri (Foreground service)
Sorulursa: tür olarak **"Özel kullanım (Special use)"** seç, açıklamaya şunu yapıştır:

> The app shows an ongoing notification with the screen-on time and battery status since the last charge. The user turns it on in the app's Settings (Lock-screen notification) and can turn it off at any time. The service keeps this notification up to date when the screen turns on or off; it cannot be done with a scheduled job because the values must change at the moment the screen turns on.

Video linki isterse: Ayarlar → Kilit ekranı bildirimi açılıp kilit ekranında bildirimin göründüğü 20–30 saniyelik bir ekran kaydı (YouTube'a **Liste dışı** yüklenir). İsterse birlikte hazırlarız.

---

## 3. Mağaza sayfası
Sol menü: **Büyüme → Mağaza varlığı → Ana mağaza girişi**

Ana sayfa İngilizce (varsayılan dil):
- Uygulama adı, kısa açıklama, tam açıklama: `listings/en-US.txt` dosyasından kopyala.
- Uygulama simgesi: `store-graphics/icon-512.png`
- Öne çıkan grafik: `store-graphics/feature-1024x500-en.png`
- Telefon ekran görüntüleri: `store-graphics/phone-1-en.png` … `phone-5-en.png` (sırayla)
- Tablet görüntüleri: boş bırak.
→ **Kaydet**

**Diğer diller:** aynı sayfada **Çevirileri yönet → Kendi çevirilerimi ekle** → aşağıdaki dilleri seç → her dil için `listings/<kod>.txt` içindeki adı ve açıklamaları yapıştır.
**Türkçe** çeviride görselleri de değiştir: öne çıkan grafik `feature-1024x500.png`, ekran görüntüleri `phone-1.png` … `phone-6.png`. Diğer diller İngilizce görselleri gösterir.

| Dil | Dosya |
|---|---|
| Türkçe | `tr-TR.txt` |
| Deutsch | `de-DE.txt` |
| Français (France) | `fr-FR.txt` |
| Español (España) | `es-ES.txt` |
| Italiano | `it-IT.txt` |
| Português (Brasil) | `pt-BR.txt` |
| Русский | `ru-RU.txt` |
| Українська | `uk.txt` |
| Polski | `pl-PL.txt` |
| Nederlands | `nl-NL.txt` |
| العربية | `ar.txt` |
| हिन्दी | `hi-IN.txt` |
| Indonesia | `id.txt` |
| 中文 (简体) | `zh-CN.txt` |
| 日本語 | `ja-JP.txt` |
| 한국어 | `ko-KR.txt` |
| Azərbaycan | `az-AZ.txt` |

**Mağaza ayarları** (Mağaza varlığı → Mağaza ayarları):
- Uygulama kategorisi: **Araçlar**
- E-posta: `e.teknoweb@gmail.com`
- Web sitesi: boş bırakılabilir

---

## 4. Kapalı test
Sol menü: **Test et ve yayınla → Test → Kapalı test → Alfa → Kanalı yönet**

1. **Ülkeler/bölgeler** sekmesi → Ülke ekle → **Türkiye** (istersen hepsi) → Kaydet.
2. **Test kullanıcıları** sekmesi → E-posta listesi oluştur → ad: `ScreenPulse test` → en az **12 Gmail adresi** → Kaydet.
   Geri bildirim URL'si / e-postası: `e.teknoweb@gmail.com`.
3. **Sürümler** → **Yeni sürüm oluştur** → Uygulama imzalama sorulursa Google'ın önerdiği varsayılanı kabul et.
4. App bundle'lar: **app-release.aab** dosyasını yükle.
5. Sürüm notları:
   ```
   <tr-TR>
   İlk sürüm: ekran açık/kapalı süresi, pil ve uygulama kullanımı, widget'lar ve kilit ekranı bildirimi.
   </tr-TR>
   ```
6. **İleri → Kaydet**.
7. Sol menü **Yayınlamaya genel bakış** → **Değişiklikleri incelemeye gönder**.

Onaylanınca (genelde 1–3 gün) Test kullanıcıları sekmesinde **"Web'de katıl"** linki çıkar. O linki 12 kişiye gönder; her biri linke girip **Test kullanıcısı ol** der, sonra Play Store'dan uygulamayı yükler.
**14 gün boyunca** uygulama telefonlarında yüklü kalmalı (arada bir açmaları iyi olur).

---

## 5. 14 gün sonra: üretime erişim
**Kontrol paneli → Üretime erişim başvurusu yap.** Google birkaç soru sorar (testi nasıl yaptın, ne geri bildirim aldın…). Cevapları o gün birlikte yazarız.
Onaydan sonra: **Üretim → Yeni sürüm oluştur** → aynı ya da daha yeni `.aab` → incelemeye gönder → uygulama herkese açılır.
