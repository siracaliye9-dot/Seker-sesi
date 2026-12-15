# Şəkər Səsi

SiBionics GS1 rəsmi tətbiqinin bildirişlərini oxuyub qlükoza dəyərini səsli deyən kiçik Android tətbiqi.

> ⚠️ **Bu yalnız köməkçi alətdir.** Rəsmi SiBionics tətbiqinin alarmları əsas qalır — onları söndürməyin.
> Bu tətbiq bildirişləri yalnız **oxuyur**, heç birini silmir və dəyişmir. Heç bir məlumat internetə göndərilmir
> (tətbiqin internet icazəsi belə yoxdur).

## Nə edir
- SiBionics bildirişindən dəyəri tapır (`6.8 mmol/L`, `6,8`, `123 mg/dL` və s.); mətn boşdursa, bildirişin xüsusi görünüşünü də oxuyur.
- **Rejim:** yalnız aşağı/yuxarı həddən kənarda, ya da həmişə danışır.
- Hədd xaricində qaldıqca seçilmiş intervalla (standart 5 dəq.) təkrarlayır; normala qayıdanda bir dəfə xəbər verir.
- **Gecə rejimi:** seçilmiş saatlarda səsi azaldır (standart 22:00–07:00, 30%) və istəsəniz yalnız həddən kənar dəyərləri deyir.
- Dil: Azərbaycan (telefonda az səsi yoxdursa Türk səsinə keçir), Türk, Rus, İngilis. Danışılan mətnlər redaktə olunur (`{value}` yer tutucusu).
- İstəyə görə “zəngli saat” səs kanalı — telefon səssizdə olanda da eşidilir.

## Kompütersiz APK almaq
1. GitHub-da yeni repozitoriya yaradın (məsləhət: **Private**) və bu qovluqdakı faylları ora yükləyin.
2. **Actions** bölməsində “APK qur” işi avtomatik başlayır (~5 dəq.). Lazım olsa, *Run workflow* ilə əl ilə başladın.
3. Bitəndən sonra **Releases** bölməsində `SekerSesi.apk` faylını telefonda yükləyin və açın
   (brauzerə “naməlum mənbələrdən quraşdırma” icazəsi verin).

Hər qurulma eyni açarla imzalanır, ona görə yeni versiyanı köhnənin üstünə quraşdırmaq olar.

## Telefonda ilk quraşdırma
1. Tətbiqi açın → **Bildirişlərə giriş icazəsi** → “Şəkər Səsi”ni aktiv edin.
   - **Android 13+**: icazə boz/bağlıdırsa — *Tətbiq məlumatı* → sağ yuxarı ⋮ → **“Məhdud ayarlara icazə ver”**, sonra yenidən cəhd edin.
2. **Batareya optimallaşdırması** — “Şəkər Səsi” üçün söndürün (Xiaomi/Huawei/Samsung-da “Avtostart”a da icazə verin).
3. **Səsi yoxla** düyməsinə basın. Səs gəlmirsə və ya dil yanlışdırsa — *Telefonun mətn-nitq ayarları*nda Google TTS seçib dil paketini yükləyin.
4. SiBionics-dən bildiriş gəlməsini gözləyin; **Son tutulan oxunuş** bölməsində dəyər görünməlidir.

## Dəyər tutulmursa
- *Bütün bildirişləri qeyd et* seçimini aktiv edin, bir neçə dəqiqə gözləyin, *Son bildirişləri göstər*-ə baxın.
  SiBionics tətbiqinin paket adını oradan götürüb *Mənbə tətbiq paket adı* sahəsinə yazın. Sonra diaqnostikanı söndürün.
- SiBionics tətbiqində davamlı (status sətrində qalan) bildirişin açıq olduğundan əmin olun.

## Texniki
Kotlin, `NotificationListenerService` + `TextToSpeech`, minSdk 26 (Android 8+). Kod: `app/src/main/java/az/glucose/speaker/`.
`app/shared.keystore` yalnız şəxsi imzalama üçündür (parol `android`) — Play Store üçün deyil.
