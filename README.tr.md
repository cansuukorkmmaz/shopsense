# ShopSense

[![CI](https://github.com/cansuukorkmmaz/shopsense/actions/workflows/ci.yml/badge.svg)](https://github.com/cansuukorkmmaz/shopsense/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-21-orange)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5-6DB33F)

**Öneri motoru entegre bir e-ticaret backend'i.** ShopSense; kullanıcıları, ürün kataloğunu,
sepeti ve siparişleri yönetir. Kişiselleştirilmiş ürün önerilerini, daha önce Python ile
geliştirdiğim [hybrid-recommendation-engine](https://github.com/cansuukorkmmaz/hybrid-recommendation-engine)
servisinden alır. Bu servis ayrı bir mikroservis olarak çalışır. Her görüntüleme, sepete ekleme ve
satın alma, öneri motoruna örtük geri bildirim olarak iletilir. Öneri servisi yavaşlar ya da
yanıt vermezse ShopSense çalışmaya devam eder ve popüler ürünleri sunar.

> English: [README.md](README.md)

## Öne çıkanlar

| Alan | Uygulananlar |
|---|---|
| REST API | Kimlik doğrulama, kullanıcı, katalog arama (filtre, sayfalama, sıralama), sepet, sipariş, sipariş yaşam döngüsü, yönetici uç noktaları; RFC 9457 hata formatı; OpenAPI / Swagger UI |
| Güvenlik | Spring Security, durumsuz JWT (HS256), BCrypt, rol tabanlı yetkilendirme (`CUSTOMER`, `ADMIN`) |
| Kalıcılık | PostgreSQL, JPA/Hibernate, Flyway migrasyonları, siparişte kötümser kilit (stoktan fazla satış yok), üründe iyimser kilit, siparişte fiyat anlık görüntüsü |
| Mikroservis entegrasyonu | Zaman aşımlı `RestClient`, **Resilience4j circuit breaker + retry**, yedek (fallback) davranış, commit sonrası asenkron olay iletimi |
| Önbellek | Redis: kullanıcı başına öneri listesi (yeni etkileşimde silinir) ve popüler ürünler; Redis çökerse istek hata vermez |
| Test | JUnit 5, Mockito, WireMock, **Testcontainers** (gerçek PostgreSQL + Redis), JaCoCo |
| Operasyon | Çok aşamalı Docker imajı, dört servisi **tek komutla** başlatan Docker Compose, Actuator, uçtan uca duman testi içeren GitHub Actions CI |

Mimari diyagramları ve tasarım kararlarının ayrıntısı İngilizce README'de yer alıyor. Kısaca:

- **Ortak kimlik SKU'dur.** Ürünün `sku` alanı, öneri motorundaki ürün kimliğidir. İki servis
  veritabanı paylaşmaz. Demo kataloğu, motorun imaj oluşturulurken eğittiği demo modelle aynı
  kimlikleri kullanır; bu sayede öneriler kurulumdan hemen sonra çalışır.
- **Önce kaydet, sonra ilet.** Etkileşimler iş işlemiyle birlikte PostgreSQL'e yazılır. Commit
  gerçekleştikten sonra sınırlı bir thread havuzu üzerinden motora gönderilir. Geri alınan bir
  sipariş motora hiç ulaşmaz ve ödeme adımının süresi motora bağlı değildir.
- **Yumuşak hata.** Bağlantı için 1 sn, okuma için 2 sn zaman aşımı, geçici hatalarda bir yeniden
  deneme ve circuit breaker kullanılır. Son 10 çağrının %50'si başarısız olursa devre açılır, 30 sn
  sonra yarı açık duruma geçer. Bir sorun olduğunda kullanıcı yine tam bir liste alır
  (`source: FALLBACK`).
- **Sinyal ağırlıkları:** görüntüleme = 1, sepete ekleme = 3, satın alma = 5.

## Hızlı başlangıç (Windows dahil)

Gereksinim: [Docker Desktop](https://www.docker.com/products/docker-desktop/) ve Git.

```powershell
git clone https://github.com/cansuukorkmmaz/shopsense.git
cd shopsense
docker compose up --build
```

İlk derleme birkaç dakika sürer. Öneri motoru da GitHub reposundan derlenir ve demo modelini
eğitir. Ardından:

| Adres | Açıklama |
|---|---|
| http://localhost:8080/swagger-ui.html | ShopSense API'si (tüm uç noktaları tarayıcıdan deneyebilirsin) |
| http://localhost:8000 | Öneri motorunun demo arayüzü |
| http://localhost:8080/actuator/health | Sağlık kontrolü |

**Yönetici hesabı:** `admin@shopsense.local`. `ADMIN_PASSWORD` tanımlanmadıysa rastgele bir şifre
üretilir ve loga bir kez yazılır: `docker compose logs app | findstr /C:"admin account"`.

Herhangi bir ayar gerekmez. Port, şifre ya da gizli anahtarları değiştirmek için `.env.example`
dosyasını `.env` adıyla kopyalayıp düzenleyebilirsin (`.env` git'e eklenmez).

**Yedek davranışı görmek için:** `docker compose stop recommender` komutundan sonra
`/api/recommendations` yine ürün döndürür, ancak `"source": "FALLBACK"` olur. Birkaç başarısız
çağrının ardından `/actuator/circuitbreakers` (admin token ile) devrenin `OPEN` olduğunu gösterir.

## Testler

Her push'ta tüm testler GitHub Actions'ta otomatik çalışır. Yerelde çalıştırmak için JDK 21,
Maven 3.9+ ve Docker gerekir: `mvn verify`.

Birim testleri Docker gerektirmez. Entegrasyon testleri (`*IT`) Testcontainers ile gerçek
PostgreSQL ve Redis kullanır; bu yüzden Docker'ın açık olması gerekir. Kapsam raporu
`target/site/jacoco/index.html` dosyasına yazılır. CI, her iki test grubunu çalıştırdıktan sonra
sistemi Docker Compose ile ayağa kaldırır ve [`scripts/smoke-test.sh`](scripts/smoke-test.sh)
betiğini çalıştırır.

## Proje hakkında

ShopSense, Python ile geliştirdiğim bir yapay zekâ servisinin kurumsal standartlardaki bir Java
sistemine nasıl entegre edilebileceğini göstermek için hazırlandı. **Bu repodaki kod, benim
belirlediğim kapsam ve gereksinimlere göre, isteğim üzerine Claude (Anthropic'in yapay zekâ
modeli) tarafından yazılmıştır.** Entegre edilen öneri motoru ise daha önce geliştirdiğim kendi
projemdir.

## Lisans

[MIT](LICENSE)
