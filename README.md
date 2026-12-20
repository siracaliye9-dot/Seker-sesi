# Şəkər Səsi

SiBionics GS1 rəsmi tətbiqinin bildirişlərini oxuyub qlükoza dəyərini səsli deyən və **şəkər gündəliyi** aparan Android tətbiqi.

## Gündəlik (2.0)
- Sensordan gələn hər dəyər avtomatik yadda saxlanır (4 dəqiqədə ən çox bir dəfə).
- Mikrofonu basıb Azərbaycanca danışın: “novorapid 4 vahid, 150 qram kartof fri, 200 kola”. AI agent (Google Gemini) insulini və yeməyi ayırır, karbohidratı təxmin edir; siz yoxlayıb saxlayırsınız.
- Açar yoxdursa, sadə qaydalarla oxuyur (şəkər və insulin), karbohidratı əl ilə yazırsınız.
- Hesabat: orta şəkər, normada keçən vaxt %, aşağı/yüksək %, dəyişkənlik, GMI, gündəlik insulin və karbohidrat, qrafik. “Hesabatı göndər” ilə WhatsApp-a və ya həkimə.
- AI açarı: aistudio.google.com → Get API key → tətbiqdə *Ayarlar*-a yapışdırın. AI-yə yalnız qeydin mətni göndərilir; sensor dəyərləri telefondan çıxmır.

> ⚠️ **Bu yalnız köməkçi alətdir.** Rəsmi SiBionics tətbiqinin alarmları əsas qalır — onları söndürməyin.
> Bu tətbiq bildirişləri yalnız **oxuyur**, heç birini silmir və dəyişmir. İnternetə yalnız AI açarı yazılıbsa,
> səsli/yazılı qeydin mətni Google Gemini-yə göndərilir.

## Nə edir
- SiBionics bildirişindən dəyəri tapır (`6.8 mmol/L`, `6,8`, `123 mg/dL` və s.); mətn boşdursa, bildirişin xüsusi görünüşünü də oxuyur.
- **Rejim:** standart olaraq hər yeni dəyəri deyir (dəyər dəyişən kimi; dəyişməyibsə 5 dəqiqədən bir). İstəsəniz, yalnız aşağı/yüksək olanda.
- Arxa planda daimi işləmək üçün bildiriş panelində “Şəkər Səsi” bildirişi qalır (orada son dəyər də görünür); telefon yenidən açılanda özü başlayır.
- **Gecə rejimi:** seçilmiş saatlarda səsi azaldır (standart 22:00–07:00, 30%). İstəsəniz, gecə yalnız həddən kənar dəyərləri desin.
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
2. Tətbiq açılanda **bildiriş icazəsi** və **batareya məhdudiyyətini götürmək** üçün özü soruşur — hər ikisinə “İcazə ver” deyin.
   Yuxarıdakı bütün sətirlərdə ✅ olmalıdır.
   - **Xiaomi/Redmi/POCO:** Ayarlar → Tətbiqlər → Şəkər Səsi → **Avtostart: aktiv**, **Batareya qənaəti: Məhdudiyyət yoxdur**.
   - **Samsung:** Ayarlar → Batareya → Arxa plan istifadə limitləri → “Heç vaxt yuxuya getməyən tətbiqlər”ə əlavə edin.
   - **Huawei/Honor:** Ayarlar → Batareya → Tətbiq başlatma → Şəkər Səsi: əl ilə idarə, hər üç açar aktiv.
   - Son tətbiqlər siyahısında “Şəkər Səsi”ni kilidləyin (🔒), “hamısını təmizlə” onu bağlamasın.
3. **Səsi yoxla** düyməsinə basın. Səs gəlmirsə və ya dil yanlışdırsa — *Telefonun mətn-nitq ayarları*nda Google TTS seçib dil paketini yükləyin.
4. SiBionics-dən bildiriş gəlməsini gözləyin; **Son tutulan oxunuş** bölməsində dəyər görünməlidir.

## Dəyər tutulmursa
- *Bütün bildirişləri qeyd et* seçimini aktiv edin, bir neçə dəqiqə gözləyin, *Son bildirişləri göstər*-ə baxın.
  SiBionics tətbiqinin paket adını oradan götürüb *Mənbə tətbiq paket adı* sahəsinə yazın. Sonra diaqnostikanı söndürün.
- SiBionics tətbiqində davamlı (status sətrində qalan) bildirişin açıq olduğundan əmin olun.

## Texniki
Kotlin, `NotificationListenerService` + `TextToSpeech`, minSdk 26 (Android 8+). Kod: `app/src/main/java/az/glucose/speaker/`.
`app/shared.keystore` yalnız şəxsi imzalama üçündür (parol `android`) — Play Store üçün deyil.
