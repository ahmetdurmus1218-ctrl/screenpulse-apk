# Play Store listing texts in every app language. Run: python3 play-store/tools/listings.py
# Writes play-store/listings/<play-code>.txt and checks Play's length limits.
import os

L = {}

L['tr-TR'] = dict(name="ScreenPulse: Ekran ve Pil",
short="Son şarjdan bu yana ekran süresi, pil ve uygulama kullanımı. Reklamsız.",
full="""ScreenPulse, telefonunuzu son şarjdan bu yana nasıl kullandığınızı tek bakışta gösterir.

• Ekran açık ve kapalı süresi: Son şarjdan bu yana ekran ne kadar açık kaldı, ne kadar uykudaydı.
• Pil takibi: Pil yüzdesi, şarj geçmişi ve pilin nasıl azaldığını gösteren grafik.
• Uygulama kullanımı: En çok hangi uygulamaları kullandığınızı ve ne kadar süre açık kaldıklarını görün.
• Arka planda medya: Ekran kapalıyken müzik veya video çalan uygulamaların süresini de ölçün (isteğe bağlı).
• 3D telefon kartı: Tüm bilgiler, dokununca detayları açılan hareketli bir 3D telefonda.
• Grafikler: Günlük kullanım, ekran süresi ve pil grafikleri.
• Ana ekran widget'ları: Yedi farklı boyutta, açık ve koyu temalı widget'lar.
• Kilit ekranı bildirimi: Ekran süresini kilit ekranında görün; beş farklı görünüm.
• 18 dil desteği, açık ve koyu tema.

Gizliliğiniz önce gelir:
• İnternet izni yok: Hiçbir veri telefonunuzdan çıkmaz.
• Reklam yok, takip yok, hesap gerekmez.
• Tüm bilgiler yalnızca telefonunuzda saklanır.

Not: Uygulama kullanımını gösterebilmek için Android'in "Kullanım erişimi" izni gerekir. Bu izni uygulama içinden tek dokunuşla açabilir, istediğiniz zaman geri alabilirsiniz.""")

L['en-US'] = dict(name="ScreenPulse: Screen & Battery",
short="Screen time, battery and app usage since your last charge. Widgets, no ads.",
full="""ScreenPulse shows at a glance how you've used your phone since the last charge.

• Screen on and off time: how long the screen was on, and how long the phone slept, since the last charge.
• Battery tracking: battery level, charge history and a chart of how the battery drained.
• App usage: see which apps you used most and for how long.
• Background media: also measure apps playing music or video while the screen is off (optional).
• 3D phone card: everything on a floating 3D phone that opens into details with a tap.
• Charts: daily usage, screen time and battery charts.
• Home screen widgets: seven sizes, light and dark.
• Lock screen notification: see your screen time on the lock screen, in five looks.
• 18 languages, light and dark theme.

Your privacy comes first:
• No internet permission: no data ever leaves your phone.
• No ads, no tracking, no account.
• Everything is stored only on your phone.

Note: to show app usage, Android's "Usage access" permission is needed. You can turn it on from the app with one tap and revoke it any time.""")

L['de-DE'] = dict(name="ScreenPulse: Bildschirm & Akku",
short="Bildschirmzeit, Akku und App-Nutzung seit dem letzten Laden. Widgets, werbefrei.",
full="""ScreenPulse zeigt auf einen Blick, wie du dein Handy seit dem letzten Laden genutzt hast.

• Bildschirm an und aus: wie lange der Bildschirm seit dem letzten Laden an war und wie lange das Handy geschlafen hat.
• Akku: Ladestand, Ladeverlauf und ein Diagramm, wie sich der Akku entladen hat.
• App-Nutzung: welche Apps du am meisten genutzt hast und wie lange.
• Medien im Hintergrund: misst auch Apps, die bei ausgeschaltetem Bildschirm Musik oder Videos abspielen (optional).
• 3D-Handykarte: alles auf einem schwebenden 3D-Handy, das sich mit einem Tippen in die Details öffnet.
• Diagramme: tägliche Nutzung, Bildschirmzeit und Akku.
• Startbildschirm-Widgets: sieben Größen, hell und dunkel.
• Sperrbildschirm-Benachrichtigung: deine Bildschirmzeit auf dem Sperrbildschirm, in fünf Designs.
• 18 Sprachen, helles und dunkles Design.

Deine Privatsphäre zuerst:
• Keine Internetberechtigung: Keine Daten verlassen dein Handy.
• Keine Werbung, kein Tracking, kein Konto.
• Alles wird nur auf deinem Handy gespeichert.

Hinweis: Um die App-Nutzung anzuzeigen, braucht Android die Berechtigung „Zugriff auf Nutzungsdaten“. Du kannst sie in der App mit einem Tippen aktivieren und jederzeit widerrufen.""")

L['fr-FR'] = dict(name="ScreenPulse: Écran & Batterie",
short="Temps d'écran, batterie et usage des apps depuis la dernière charge. Sans pub.",
full="""ScreenPulse montre d'un coup d'œil comment vous avez utilisé votre téléphone depuis la dernière charge.

• Écran allumé et éteint : combien de temps l'écran est resté allumé, et combien de temps le téléphone a dormi, depuis la dernière charge.
• Batterie : niveau, historique de charge et graphique de la décharge.
• Usage des apps : les applications que vous avez le plus utilisées, et pendant combien de temps.
• Médias en arrière-plan : mesure aussi les apps qui lisent de la musique ou des vidéos écran éteint (facultatif).
• Carte téléphone 3D : tout sur un téléphone 3D flottant qui s'ouvre sur les détails d'un simple appui.
• Graphiques : usage quotidien, temps d'écran et batterie.
• Widgets pour l'écran d'accueil : sept tailles, clairs et sombres.
• Notification sur l'écran de verrouillage : votre temps d'écran sur l'écran de verrouillage, en cinq styles.
• 18 langues, thème clair et sombre.

Votre vie privée d'abord :
• Aucune autorisation Internet : aucune donnée ne quitte votre téléphone.
• Pas de pub, pas de suivi, pas de compte.
• Tout est stocké uniquement sur votre téléphone.

Remarque : pour afficher l'usage des apps, Android demande l'autorisation « Accès aux données d'utilisation ». Vous pouvez l'activer depuis l'app d'un seul appui et la retirer à tout moment.""")

L['es-ES'] = dict(name="ScreenPulse: Uso y Batería",
short="Tiempo de pantalla, batería y uso de apps desde la última carga. Sin anuncios.",
full="""ScreenPulse muestra de un vistazo cómo has usado tu móvil desde la última carga.

• Pantalla encendida y apagada: cuánto tiempo estuvo encendida la pantalla y cuánto durmió el móvil desde la última carga.
• Batería: nivel, historial de carga y un gráfico de cómo se descargó.
• Uso de apps: qué aplicaciones usaste más y durante cuánto tiempo.
• Multimedia en segundo plano: mide también las apps que reproducen música o vídeo con la pantalla apagada (opcional).
• Tarjeta de móvil 3D: todo en un móvil 3D flotante que se abre en detalle con un toque.
• Gráficos: uso diario, tiempo de pantalla y batería.
• Widgets para la pantalla de inicio: siete tamaños, claros y oscuros.
• Notificación en la pantalla de bloqueo: tu tiempo de pantalla en la pantalla de bloqueo, con cinco estilos.
• 18 idiomas, tema claro y oscuro.

Tu privacidad primero:
• Sin permiso de Internet: ningún dato sale de tu móvil.
• Sin anuncios, sin rastreo, sin cuenta.
• Todo se guarda solo en tu móvil.

Nota: para mostrar el uso de apps, Android necesita el permiso «Acceso a datos de uso». Puedes activarlo desde la app con un toque y retirarlo cuando quieras.""")

L['it-IT'] = dict(name="ScreenPulse: Uso e Batteria",
short="Tempo schermo, batteria e uso delle app dall'ultima ricarica. Senza pubblicità.",
full="""ScreenPulse mostra a colpo d'occhio come hai usato il telefono dall'ultima ricarica.

• Schermo acceso e spento: per quanto tempo lo schermo è rimasto acceso e quanto ha dormito il telefono dall'ultima ricarica.
• Batteria: livello, cronologia di ricarica e un grafico di come si è scaricata.
• Uso delle app: quali app hai usato di più e per quanto tempo.
• Media in background: misura anche le app che riproducono musica o video a schermo spento (facoltativo).
• Scheda telefono 3D: tutto su un telefono 3D fluttuante che si apre nei dettagli con un tocco.
• Grafici: uso giornaliero, tempo di schermo e batteria.
• Widget per la schermata Home: sette dimensioni, chiari e scuri.
• Notifica sulla schermata di blocco: il tuo tempo di schermo sulla schermata di blocco, in cinque stili.
• 18 lingue, tema chiaro e scuro.

La tua privacy prima di tutto:
• Nessun permesso Internet: nessun dato lascia il tuo telefono.
• Niente pubblicità, niente tracciamento, nessun account.
• Tutto è salvato solo sul tuo telefono.

Nota: per mostrare l'uso delle app, Android richiede il permesso «Accesso ai dati di utilizzo». Puoi attivarlo dall'app con un tocco e revocarlo in qualsiasi momento.""")

L['pt-BR'] = dict(name="ScreenPulse: Tela e Bateria",
short="Tempo de tela, bateria e uso de apps desde a última carga. Sem anúncios.",
full="""O ScreenPulse mostra de relance como você usou o celular desde a última carga.

• Tela ligada e desligada: quanto tempo a tela ficou ligada e quanto tempo o celular dormiu desde a última carga.
• Bateria: nível, histórico de carga e um gráfico de como ela descarregou.
• Uso de apps: quais apps você mais usou e por quanto tempo.
• Mídia em segundo plano: mede também apps que tocam música ou vídeo com a tela desligada (opcional).
• Cartão de celular 3D: tudo em um celular 3D flutuante que abre os detalhes com um toque.
• Gráficos: uso diário, tempo de tela e bateria.
• Widgets para a tela inicial: sete tamanhos, claros e escuros.
• Notificação na tela de bloqueio: seu tempo de tela na tela de bloqueio, em cinco estilos.
• 18 idiomas, tema claro e escuro.

Sua privacidade em primeiro lugar:
• Sem permissão de internet: nenhum dado sai do seu celular.
• Sem anúncios, sem rastreamento, sem conta.
• Tudo fica salvo só no seu celular.

Observação: para mostrar o uso de apps, o Android precisa da permissão "Acesso ao uso". Você pode ativá-la no app com um toque e revogá-la quando quiser.""")

L['ru-RU'] = dict(name="ScreenPulse: Экран и батарея",
short="Время экрана, батарея и приложения с последней зарядки. Без рекламы.",
full="""ScreenPulse с первого взгляда показывает, как вы пользовались телефоном с последней зарядки.

• Экран включён и выключен: сколько времени экран был включён и сколько телефон спал с последней зарядки.
• Батарея: уровень заряда, история зарядок и график разряда.
• Использование приложений: какими приложениями вы пользовались больше всего и как долго.
• Медиа в фоне: учитывает и приложения, которые играют музыку или видео при выключенном экране (по желанию).
• 3D-карточка телефона: всё на парящем 3D-телефоне, который открывает подробности одним касанием.
• Графики: ежедневное использование, время экрана и батарея.
• Виджеты для главного экрана: семь размеров, светлые и тёмные.
• Уведомление на экране блокировки: время экрана прямо на экране блокировки, пять вариантов вида.
• 18 языков, светлая и тёмная тема.

Ваша конфиденциальность прежде всего:
• Нет доступа к интернету: никакие данные не покидают телефон.
• Без рекламы, без отслеживания, без аккаунта.
• Всё хранится только на вашем телефоне.

Примечание: чтобы показывать использование приложений, Android требует разрешение «Доступ к истории использования». Его можно включить из приложения одним касанием и отозвать в любой момент.""")

L['uk'] = dict(name="ScreenPulse: Екран і батарея",
short="Час екрана, батарея та використання застосунків з останнього заряджання.",
full="""ScreenPulse з першого погляду показує, як ви користувалися телефоном з останнього заряджання.

• Екран увімкнено й вимкнено: скільки часу екран був увімкнений і скільки телефон спав з останнього заряджання.
• Батарея: рівень заряду, історія заряджань і графік розряду.
• Використання застосунків: якими застосунками ви користувалися найбільше і як довго.
• Медіа у фоні: враховує й застосунки, що відтворюють музику чи відео при вимкненому екрані (за бажанням).
• 3D-картка телефона: усе на 3D-телефоні, що ширяє і відкриває подробиці одним дотиком.
• Графіки: щоденне використання, час екрана і батарея.
• Віджети для головного екрана: сім розмірів, світлі й темні.
• Сповіщення на екрані блокування: час екрана просто на екрані блокування, п'ять варіантів вигляду.
• 18 мов, світла і темна тема.

Ваша приватність понад усе:
• Немає доступу до інтернету: жодні дані не залишають телефон.
• Без реклами, без стеження, без облікового запису.
• Усе зберігається лише на вашому телефоні.

Примітка: щоб показувати використання застосунків, Android потребує дозволу «Доступ до даних про використання». Його можна увімкнути із застосунку одним дотиком і відкликати будь-коли.""")

L['pl-PL'] = dict(name="ScreenPulse: Ekran i bateria",
short="Czas ekranu, bateria i użycie aplikacji od ostatniego ładowania. Bez reklam.",
full="""ScreenPulse pokazuje w skrócie, jak korzystałeś z telefonu od ostatniego ładowania.

• Ekran włączony i wyłączony: jak długo ekran był włączony, a jak długo telefon spał od ostatniego ładowania.
• Bateria: poziom naładowania, historia ładowania i wykres rozładowania.
• Użycie aplikacji: z których aplikacji korzystałeś najczęściej i jak długo.
• Multimedia w tle: mierzy też aplikacje odtwarzające muzykę lub wideo przy wyłączonym ekranie (opcjonalnie).
• Karta telefonu 3D: wszystko na unoszącym się telefonie 3D, który jednym dotknięciem otwiera szczegóły.
• Wykresy: dzienne użycie, czas ekranu i bateria.
• Widżety na ekran główny: siedem rozmiarów, jasne i ciemne.
• Powiadomienie na ekranie blokady: czas ekranu na ekranie blokady, w pięciu stylach.
• 18 języków, jasny i ciemny motyw.

Twoja prywatność na pierwszym miejscu:
• Brak uprawnienia do internetu: żadne dane nie opuszczają telefonu.
• Bez reklam, bez śledzenia, bez konta.
• Wszystko jest przechowywane tylko na Twoim telefonie.

Uwaga: aby pokazywać użycie aplikacji, Android wymaga uprawnienia „Dostęp do danych o użyciu”. Możesz je włączyć w aplikacji jednym dotknięciem i w każdej chwili cofnąć.""")

L['nl-NL'] = dict(name="ScreenPulse: Scherm en accu",
short="Schermtijd, accu en app-gebruik sinds de laatste keer opladen. Zonder reclame.",
full="""ScreenPulse laat in één oogopslag zien hoe je je telefoon sinds de laatste keer opladen hebt gebruikt.

• Scherm aan en uit: hoe lang het scherm aan was en hoe lang de telefoon sliep sinds de laatste keer opladen.
• Accu: accuniveau, laadgeschiedenis en een grafiek van hoe de accu leegliep.
• App-gebruik: welke apps je het meest gebruikte en hoe lang.
• Media op de achtergrond: meet ook apps die muziek of video afspelen terwijl het scherm uit is (optioneel).
• 3D-telefoonkaart: alles op een zwevende 3D-telefoon die met één tik de details opent.
• Grafieken: dagelijks gebruik, schermtijd en accu.
• Widgets voor het startscherm: zeven formaten, licht en donker.
• Melding op het vergrendelscherm: je schermtijd op het vergrendelscherm, in vijf stijlen.
• 18 talen, licht en donker thema.

Je privacy eerst:
• Geen internettoestemming: er verlaten geen gegevens je telefoon.
• Geen advertenties, geen tracking, geen account.
• Alles wordt alleen op je telefoon opgeslagen.

Let op: om app-gebruik te tonen heeft Android de toestemming 'Gebruikstoegang' nodig. Je zet die in de app met één tik aan en kunt hem altijd weer intrekken.""")

L['ar'] = dict(name="ScreenPulse: الشاشة والبطارية",
short="مدة الشاشة والبطارية واستخدام التطبيقات منذ آخر شحن. بدون إعلانات.",
full="""يعرض ScreenPulse بنظرة واحدة كيف استخدمت هاتفك منذ آخر شحن.

• تشغيل الشاشة وإطفاؤها: كم بقيت الشاشة مضاءة وكم نام الهاتف منذ آخر شحن.
• البطارية: مستوى الشحن وسجل الشحن ورسم بياني لكيفية نفادها.
• استخدام التطبيقات: أكثر التطبيقات التي استخدمتها ولأي مدة.
• الوسائط في الخلفية: يقيس أيضًا التطبيقات التي تشغّل الموسيقى أو الفيديو والشاشة مطفأة (اختياري).
• بطاقة هاتف ثلاثية الأبعاد: كل شيء على هاتف ثلاثي الأبعاد عائم يفتح التفاصيل بلمسة.
• رسوم بيانية: الاستخدام اليومي ومدة الشاشة والبطارية.
• أدوات للشاشة الرئيسية: سبعة أحجام، فاتحة وداكنة.
• إشعار على شاشة القفل: مدة الشاشة على شاشة القفل، بخمسة أشكال.
• 18 لغة، مظهر فاتح وداكن.

خصوصيتك أولًا:
• لا يوجد إذن إنترنت: لا تغادر أي بيانات هاتفك.
• بلا إعلانات، بلا تتبع، بلا حساب.
• كل شيء يُحفظ على هاتفك فقط.

ملاحظة: لعرض استخدام التطبيقات يحتاج أندرويد إلى إذن «الوصول إلى بيانات الاستخدام». يمكنك تفعيله من التطبيق بلمسة واحدة وإلغاؤه في أي وقت.""")

L['hi-IN'] = dict(name="ScreenPulse: स्क्रीन और बैटरी",
short="पिछली चार्जिंग से स्क्रीन टाइम, बैटरी और ऐप का इस्तेमाल। कोई विज्ञापन नहीं।",
full="""ScreenPulse एक नज़र में दिखाता है कि पिछली चार्जिंग के बाद से आपने फ़ोन कैसे इस्तेमाल किया।

• स्क्रीन चालू और बंद: पिछली चार्जिंग से स्क्रीन कितनी देर चालू रही और फ़ोन कितनी देर सोया।
• बैटरी: बैटरी स्तर, चार्जिंग इतिहास और बैटरी कैसे घटी इसका चार्ट।
• ऐप का इस्तेमाल: आपने कौन से ऐप सबसे ज़्यादा और कितनी देर इस्तेमाल किए।
• बैकग्राउंड मीडिया: स्क्रीन बंद होने पर गाना या वीडियो चलाने वाले ऐप भी मापें (वैकल्पिक)।
• 3D फ़ोन कार्ड: सब कुछ एक तैरते 3D फ़ोन पर, जो एक टैप में विवरण खोलता है।
• चार्ट: रोज़ का इस्तेमाल, स्क्रीन टाइम और बैटरी।
• होम स्क्रीन विजेट: सात आकार, हल्के और गहरे।
• लॉक स्क्रीन सूचना: लॉक स्क्रीन पर अपना स्क्रीन टाइम देखें, पाँच रूपों में।
• 18 भाषाएँ, हल्की और गहरी थीम।

आपकी निजता सबसे पहले:
• इंटरनेट अनुमति नहीं: कोई भी डेटा आपके फ़ोन से बाहर नहीं जाता।
• कोई विज्ञापन नहीं, कोई ट्रैकिंग नहीं, कोई खाता नहीं।
• सब कुछ सिर्फ़ आपके फ़ोन पर सहेजा जाता है।

ध्यान दें: ऐप का इस्तेमाल दिखाने के लिए Android को "इस्तेमाल का ऐक्सेस" अनुमति चाहिए। आप इसे ऐप से एक टैप में चालू कर सकते हैं और कभी भी वापस ले सकते हैं।""")

L['id'] = dict(name="ScreenPulse: Layar & Baterai",
short="Waktu layar, baterai, dan pemakaian aplikasi sejak cas terakhir. Tanpa iklan.",
full="""ScreenPulse menunjukkan sekilas bagaimana Anda memakai ponsel sejak pengisian terakhir.

• Layar menyala dan mati: berapa lama layar menyala dan berapa lama ponsel tidur sejak pengisian terakhir.
• Baterai: level baterai, riwayat pengisian, dan grafik bagaimana baterai berkurang.
• Penggunaan aplikasi: aplikasi mana yang paling sering dipakai dan berapa lama.
• Media di latar belakang: ukur juga aplikasi yang memutar musik atau video saat layar mati (opsional).
• Kartu ponsel 3D: semuanya di ponsel 3D melayang yang membuka detail dengan sekali ketuk.
• Grafik: penggunaan harian, waktu layar, dan baterai.
• Widget layar utama: tujuh ukuran, terang dan gelap.
• Notifikasi layar kunci: lihat waktu layar di layar kunci, dalam lima tampilan.
• 18 bahasa, tema terang dan gelap.

Privasi Anda yang utama:
• Tanpa izin internet: tidak ada data yang keluar dari ponsel Anda.
• Tanpa iklan, tanpa pelacakan, tanpa akun.
• Semua hanya disimpan di ponsel Anda.

Catatan: untuk menampilkan penggunaan aplikasi, Android memerlukan izin "Akses penggunaan". Anda bisa mengaktifkannya dari aplikasi dengan sekali ketuk dan mencabutnya kapan saja.""")

L['zh-CN'] = dict(name="ScreenPulse：屏幕与电池",
short="自上次充电以来的屏幕时间、电池和应用使用情况。无广告。",
full="""ScreenPulse 让你一眼看清自上次充电以来手机的使用情况。

• 亮屏与熄屏时间：自上次充电以来屏幕亮了多久，手机休眠了多久。
• 电池：电量、充电记录以及电量下降曲线。
• 应用使用：哪些应用用得最多，各用了多长时间。
• 后台媒体：也可统计熄屏时播放音乐或视频的应用（可选）。
• 3D 手机卡片：所有信息都在一部悬浮的 3D 手机上，轻点即可查看详情。
• 图表：每日使用、屏幕时间和电池。
• 主屏幕小部件：七种尺寸，浅色和深色。
• 锁屏通知：在锁屏上查看屏幕时间，五种样式可选。
• 支持 18 种语言，浅色和深色主题。

隐私优先：
• 没有网络权限：任何数据都不会离开你的手机。
• 无广告、无跟踪、无需账号。
• 所有信息只保存在你的手机上。

注意：要显示应用使用情况，需要 Android 的"使用情况访问权限"。可在应用内一键开启，并可随时撤销。""")

L['ja-JP'] = dict(name="ScreenPulse：画面とバッテリー",
short="前回の充電からの画面時間・バッテリー・アプリ使用状況。広告なし。",
full="""ScreenPulse は、前回の充電からスマホをどう使ったかをひと目で表示します。

• 画面オン／オフ時間：前回の充電から画面がどれだけ点いていたか、どれだけスリープしていたか。
• バッテリー：残量、充電履歴、減り方のグラフ。
• アプリ使用状況：よく使ったアプリとその時間。
• バックグラウンドのメディア：画面オフ中に音楽や動画を再生したアプリも計測（任意）。
• 3D スマホカード：浮かぶ 3D スマホにすべてを表示。タップで詳細が開きます。
• グラフ：毎日の使用状況、画面時間、バッテリー。
• ホーム画面ウィジェット：7 サイズ、ライトとダーク。
• ロック画面の通知：画面時間をロック画面に表示。5 種類のデザイン。
• 18 言語、ライト／ダークテーマ。

プライバシー最優先：
• インターネット権限なし：データがスマホの外に出ることはありません。
• 広告なし、トラッキングなし、アカウント不要。
• すべての情報はスマホの中だけに保存されます。

注：アプリの使用状況を表示するには、Android の「使用状況へのアクセス」権限が必要です。アプリからワンタップでオンにでき、いつでも取り消せます。""")

L['ko-KR'] = dict(name="ScreenPulse: 화면 및 배터리",
short="마지막 충전 이후 화면 시간, 배터리, 앱 사용량. 광고 없음.",
full="""ScreenPulse는 마지막 충전 이후 휴대폰을 어떻게 사용했는지 한눈에 보여 줍니다.

• 화면 켜짐/꺼짐 시간: 마지막 충전 이후 화면이 얼마나 켜져 있었고 휴대폰이 얼마나 잠들어 있었는지.
• 배터리: 잔량, 충전 기록, 배터리가 줄어든 그래프.
• 앱 사용량: 가장 많이 사용한 앱과 사용 시간.
• 백그라운드 미디어: 화면이 꺼진 동안 음악이나 동영상을 재생한 앱도 측정(선택).
• 3D 휴대폰 카드: 떠 있는 3D 휴대폰에 모든 정보를 표시하고, 탭하면 자세히 열립니다.
• 차트: 일일 사용량, 화면 시간, 배터리.
• 홈 화면 위젯: 7가지 크기, 라이트와 다크.
• 잠금 화면 알림: 잠금 화면에서 화면 시간 확인, 5가지 스타일.
• 18개 언어, 라이트 및 다크 테마.

개인정보 보호가 먼저입니다:
• 인터넷 권한 없음: 어떤 데이터도 휴대폰 밖으로 나가지 않습니다.
• 광고 없음, 추적 없음, 계정 필요 없음.
• 모든 정보는 휴대폰에만 저장됩니다.

참고: 앱 사용량을 표시하려면 Android의 '사용 정보 접근' 권한이 필요합니다. 앱에서 한 번 탭으로 켤 수 있고 언제든지 취소할 수 있습니다.""")

L['az-AZ'] = dict(name="ScreenPulse: Ekran və Batareya",
short="Son şarjdan bəri ekran vaxtı, batareya və tətbiq istifadəsi. Reklamsız.",
full="""ScreenPulse telefonunuzu son şarjdan bəri necə istifadə etdiyinizi bir baxışda göstərir.

• Ekranın açıq və bağlı vaxtı: son şarjdan bəri ekran nə qədər açıq qalıb, telefon nə qədər yatıb.
• Batareya: batareya səviyyəsi, şarj tarixçəsi və batareyanın necə azaldığını göstərən qrafik.
• Tətbiq istifadəsi: ən çox hansı tətbiqləri və nə qədər istifadə etdiyinizi görün.
• Arxa planda media: ekran bağlı ikən musiqi və ya video oynadan tətbiqləri də ölçün (istəyə bağlı).
• 3D telefon kartı: bütün məlumatlar bir toxunuşla təfərrüatları açan üzən 3D telefonda.
• Qrafiklər: gündəlik istifadə, ekran vaxtı və batareya.
• Ana ekran vidcetləri: yeddi ölçü, açıq və tünd.
• Kilid ekranı bildirişi: ekran vaxtınızı kilid ekranında görün, beş fərqli görünüş.
• 18 dil, açıq və tünd tema.

Məxfiliyiniz hər şeydən önəmlidir:
• İnternet icazəsi yoxdur: heç bir məlumat telefonunuzdan çıxmır.
• Reklam yox, izləmə yox, hesab tələb olunmur.
• Bütün məlumatlar yalnız telefonunuzda saxlanılır.

Qeyd: tətbiq istifadəsini göstərmək üçün Android-in "İstifadə girişi" icazəsi lazımdır. Onu tətbiqdən bir toxunuşla aça və istənilən vaxt geri ala bilərsiniz.""")

here = os.path.dirname(os.path.abspath(__file__))
out = os.path.join(here, '..', 'listings')
os.makedirs(out, exist_ok=True)
bad = False
for code, d in L.items():
    for k, lim in (('name', 30), ('short', 80), ('full', 4000)):
        if len(d[k]) > lim:
            print(f'TOO LONG {code} {k}: {len(d[k])}/{lim}'); bad = True
    with open(os.path.join(out, f'{code}.txt'), 'w') as f:
        f.write(f"UYGULAMA ADI:\n{d['name']}\n\nKISA AÇIKLAMA:\n{d['short']}\n\nTAM AÇIKLAMA:\n{d['full']}\n")
print(len(L), 'languages', 'with errors' if bad else 'all within limits')
