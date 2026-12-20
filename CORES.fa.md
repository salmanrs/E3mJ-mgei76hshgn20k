# هسته‌های نورا

در صفحهٔ سرورها، لینک یا متن کانفیگ را وارد کن یا از «افزودن دستی» فرم پروتکل را باز کن. هنگام افزودن اشتراک، نورا تعداد پروفایل‌های سازگار با هر هستهٔ موجود را نشان می‌دهد و انتخاب را برای به‌روزرسانی بعدی ذخیره می‌کند. «ویرایش پیشرفته» ورودی لینک، JSON یا YAML سازگار با همان هسته را می‌پذیرد.

- [sing-box](https://sing-box.sagernet.org/en/docs/configuration/outbound/) از JSON برای تعریف پراکسی استفاده می‌کند. این بیلد از باینری رسمی Android استفاده می‌کند.
- [Mihomo](https://wiki.metacubex.one/en/config/proxies/) ورودی Clash YAML و معادل JSON آن را می‌گیرد. نورا ورودی‌های بخش `proxies` را جدا می‌کند. گروه‌های انتخاب، قوانین و `proxy-providers` راه‌دور هنوز وارد نمی‌شوند. برای تبدیل خودکار به هستهٔ دیگر، گزینه‌های هر پراکسی باید معادل قابل‌انتقال داشته باشند.
- [DNSTT](https://www.bamsoftware.com/software/dnstt/) در این بیلد به‌صورت مستقل اجرا می‌شود. کانفیگ فعلی یک دامنه، کلید عمومی و یک DNS resolver می‌گیرد و برای سروری است که اتصال تونل را به SOCKS هدایت می‌کند. [بستهٔ Android](https://github.com/Mygod/dnstt-plugin-android/releases/tag/v0.0.1)
- [Hiddify](https://hiddify.com/core/) از کتابخانهٔ رسمی Android نسخهٔ 6.1.0 استفاده می‌کند. از فهرست هسته‌ها آن را انتخاب کن تا پروفایل سازگار در فرایند جداگانهٔ Hiddify اجرا شود. DNSTT، Slipstream و MasterDNS انتخاب‌های مستقل هستند.
- [Slipstream](https://github.com/EndPositive/slipstream) در این بیلد با باینری مستقل Slipstream Rust روی ARM64 اجرا می‌شود. تنظیمات رایج دامنه، resolver، کنترل ازدحام، keep-alive و GSO در فرم هستند. endpoint تونل باید به SOCKS برسد. [منبع بستهٔ Android](https://github.com/dnstt-xyz/dnstt_xyz_app/releases/tag/v2.2.0)
- [MasterDNS](https://github.com/masterking32/MasterDnsVPN) با باینری مستقل Android/Termux عرضه می‌شود. فرم دامنه، resolverهای ورودی، کلید و روش رمزنگاری مطابق سرور را می‌گیرد و از حالت SOCKS5 استفاده می‌کند.

تبدیل اولیه برای تنظیمات مشترک سادهٔ VLESS، VMess، Trojan، Shadowsocks، SOCKS و HTTP است. مقادیر اختصاصی مثل XHTTP و تنظیمات پیشرفتهٔ TLS در قالب اصلی پروفایل می‌مانند. فرم ساختاریافته پارامترهای رایج را پوشش می‌دهد و مقادیر تو‌در‌تو را می‌توان در ویرایشگر پیشرفته تغییر داد.

نسخه‌های فعلی باینری‌های sing-box و DNSTT در نورا برای صفحهٔ حافظهٔ ۴ کیلوبایتی هستند. روی دستگاه ۱۶ کیلوبایتی این دو هسته در فهرست انتخاب ظاهر نمی‌شوند. DNSTT، Slipstream و MasterDNS در این پیاده‌سازی تونل TCP هستند.

کلیدهای مسیر مستقیم ایران، روسیه و چین در تنظیمات هستند و از اتصال بعدی اعمال می‌شوند. نورا داده‌های GeoIP و GeoSite را همراه APK دارد. [منبع داده‌ها](https://github.com/Chocolate4U/Iran-v2ray-rules)

## ساخت APK با همهٔ هسته‌ها

پس از ساخت libXray با اسکریپت پروژه، `python scripts/install-proxy-cores.py` را اجرا کن. اسکریپت فایل‌های ثابت‌شدهٔ Android را با SHA-256 بررسی می‌کند. سپس `gradlew :app:assembleDebug` را اجرا کن.
