# LexiWall · Duvar kağıdından İngilizce

**Her kilit açışında bir kelime.** LexiWall, YDS ve YÖKDİL'de en sık çıkan akademik kelimeleri, phrasal verbleri ve fen terimlerini anlamıyla eşleşen fotoğraflarla telefonunun duvar kağıdına dönüştürür. Okunuş, Türkçe anlam, eş anlamlılar, örnek cümle ve çevirisi ekranında; sen hiçbir şey yapmadan kelimeler kendiliğinden değişir.

## Özellikler (v0.1)
- 308 kelime: 175 akademik kelime, 55 phrasal verb, 78 fen terimi (YDS + YÖKDİL Fen)
- Her kelimede: IPA okunuş, tür, Türkçe anlam, eş anlamlılar, örnek cümle ve Türkçe çevirisi, tahmini sınav sıklığı etiketi
- Kelimeyle ilgili lisanslı fotoğraf: varsayılan olarak Openverse (Creative Commons, anahtar gerekmez), isteğe bağlı Pexels API anahtarıyla daha kaliteli fotoğraf. İnternet yoksa şık renk geçişi
- Ana ekran, kilit ekranı ya da ikisi birden
- 15 dakikadan 24 saate kadar otomatik değişim (telefon yeniden başlasa da devam eder)
- "Biliyorum" (listeden çıkar) ve "Tekrar göster" (birkaç kelime sonra yeniden getir)
- Kategori ve sıklık filtresi

## Telefona kurulum
1. Telefonundan bu deponun **Releases** sayfasını aç ve `LexiWall.apk` dosyasını indir.
2. İndirilen dosyaya dokun. "Bilinmeyen uygulamalar" uyarısı gelirse tarayıcına izin ver.
3. Kur ve aç. İlk açılışta ilk duvar kağıdı otomatik ayarlanır.

## Geliştirme
- Kotlin, Android framework API'leri (AndroidX yok), minSdk 26, targetSdk 35
- Derleme: `gradle :app:assembleRelease` (Gradle 8.11+, JDK 17, Android SDK 35)
- Her `main` push'unda GitHub Actions APK'yı derler ve `latest` sürümüne koyar.
- Kelime listesi `tools/words_*.py` dosyalarında; `python tools/build_words.py` ile `app/src/main/assets/words.json` üretilir.

## Yol haritası
- Aralıklı tekrar (Leitner kutuları) ve bildirimden "Biliyorum / Tekrar göster"
- Sınav geri sayımı (duvar kağıdında "YDS'ye 42 gün")
- Mini test: gösterilen kelimelerden 5 soruluk quiz
- Kelime listesini 1000+ kelimeye genişletme
