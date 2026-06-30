# Fotbal Tracker — Galaxy Watch 8 (Wear OS 6)

Aplicație Wear OS pentru uz personal care înregistrează un meci de fotbal
(puls, distanță GPS, viteză, sprinturi, calorii, pași) și **salvează sesiunea în
Health Connect**, de unde **Samsung Health o preia automat**.

## De ce funcționează integrarea fără SDK Samsung
Pe Watch 8, Samsung Health se sincronizează prin **Health Connect**. Scriem un
`ExerciseSessionRecord` (+ distanță, calorii, puls, pași) cu API-ul standard
`androidx.health.connect`. Nu e nevoie de Samsung Health Sensor/Data SDK și nici
de aprobare de partener — perfect pentru uz personal.

Tracking-ul live folosește **Health Services API** (`ExerciseClient`,
`ExerciseType.SOCCER`), care face fuziunea de senzori (HR, GPS, viteză, distanță).

## Structura
```
app/src/main/java/com/example/footballwatch/
  data/
    MatchMetrics.kt            # model de date + praguri (sprint, accel)
    AccelerometerTracker.kt    # metrici de fotbal din accelerometru (accel, load, HIE)
    ExerciseRepository.kt      # SINGLETON: Health Services + accelerometru, fluxuri combinate
    HealthConnectManager.kt    # scrie sesiunea în Health Connect
    PassiveMonitoringManager.kt# înregistrează detecția pasivă de fundal
  service/
    MatchTrackingService.kt    # foreground service (type=health) — sesiune vie + salvare
    FootballDetectionService.kt# ascultător pasiv: pornește/oprește automat sesiunea
    BootReceiver.kt            # re-armează detecția după reboot
  presentation/
    MatchViewModel.kt        # pornește/oprește serviciul, salvează în Health Connect
    MatchScreen.kt           # UI Wear Compose (start / live / final)
    MainActivity.kt          # permisiuni + host Compose
```

## Metrici de fotbal din accelerometru
`AccelerometerTracker` rulează la ~50 Hz pe `TYPE_LINEAR_ACCELERATION` și calculează ce
nu-ți dă Health Services:
- **accel** — schimbări bruște de ritm (accelerări/decelerări) peste `ACCEL_THRESHOLD`;
- **HIE** (high-intensity efforts) — evenimente peste `HI_THRESHOLD`;
- **player load** — sumă tip Catapult a „jerk"-ului între eșantioane (efort cumulat).

Pragurile sunt euristici simple în `AccelerometerTracker.kt` — **calibrează-le pe datele
tale** (un meci de test, apoi ajustezi `ACCEL_THRESHOLD` / `HI_THRESHOLD` / `DEBOUNCE_NANOS`).

## Pornire automată când detectează că joci
> **Limitare reală:** nicio API de pe Watch 8 nu detectează „fotbal" în mod specific.
> Platforma detectează doar că ai *început un efort fizic* (exercițiu). Deci pornirea
> automată e o euristică, nu recunoaștere de fotbal.

Cum funcționează (`PassiveMonitoringManager` + `FootballDetectionService`):
- Un **ascultător pasiv** Health Services rulează permanent în fundal (optimizat de sistem
  pentru baterie). Se înregistrează la deschiderea aplicației și la fiecare reboot
  (`BootReceiver`).
- Când sistemul raportează `USER_ACTIVITY_EXERCISE` **și** pulsul e ridicat (≥ `AUTO_START_HR`,
  implicit 120 bpm), pornim automat `MatchTrackingService` (notificare „Fotbal detectat automat").
- Când activitatea se termină, dacă sesiunea a fost pornită automat, **se oprește singură**
  și se salvează în Health Connect. O sesiune pornită manual nu se oprește automat.
- Salvarea în Health Connect e făcută de **serviciu**, nu de UI — deci un meci auto-detectat
  ajunge în Samsung Health chiar dacă n-ai deschis niciodată aplicația.

Reglaje: `AUTO_START_HR` în `FootballDetectionService.kt`. Detecția pornirii efortului are
o latență de câteva minute (limitare de platformă, pentru baterie) și se declanșează la
orice efort intens (și la alergare) — de aceea o etichetăm generic ca „fotbal".

## Pauză la pauza meciului
Butonul ⏸/▶ din ecranul activ apelează `pauseExercise()` / `resumeExercise()` din Health
Services. Pe pauză oprim și accelerometrul (ca să nu acumuleze „load" degeaba) și
re-baseline-uim eșantionul la reluare, dar **păstrăm totalurile** din prima repriză.

## Curbă reală de puls în Health Connect
În timpul meciului bufferăm fiecare citire validă de puls (30–240 bpm). La stop scriem un
`HeartRateRecord` ca **serie reală de eșantioane** → Samsung Health afișează un grafic
adevărat, nu o linie plată. Dacă seria e goală, cădem pe un singur eșantion (max).

## De ce un foreground service
Un meci durează 90 min cu ecranul stins. Fără un `ForegroundService` de tip `health`,
sistemul ar suspenda procesul și ai pierde update-urile. Serviciul nu deține metricile —
le deține singleton-ul `ExerciseRepository` — el doar ține procesul programat și afișează
notificarea persistentă cerută de Android pentru sesiuni lungi de senzori.

## Build & sideload pe Watch 8 (fără cablu — ceasul n-are USB)
1. **Android Studio** (Ladybug+). Deschide folderul, lasă Gradle să sincronizeze.
2. Pe ceas: `Setări → Despre ceas → Software` → atinge de 7 ori **Versiune software**
   ca să activezi **Opțiuni dezvoltator**.
3. `Setări → Opțiuni dezvoltator` → activează **Depanare ADB** și
   **Depanare prin Wi-Fi**. Notează IP-ul afișat. Ceasul și PC-ul pe **același Wi-Fi**.
4. Pe PC (PowerShell):
   ```powershell
   adb connect <IP_CEAS>:5555
   adb devices            # confirmă că apare ceasul
   ```
   (la prima conectare confirmă pe ceas dialogul „Permite depanarea").
5. Rulează din Android Studio (selectează ceasul ca target) sau:
   ```powershell
   .\gradlew installDebug
   ```

## Permisiuni la prima rulare
- **Senzori corporali / Activitate fizică / Locație** — cerute de aplicație la pornire.
- **Health Connect** — aplicația cere drepturile de scriere. Dacă providerul nu e
  prezent, instalează/activează „Health Connect" (pe Wear OS 6 vine integrat în sistem).

## Verifică integrarea Samsung Health
După un meci (Start → Stop):
1. Deschide **Samsung Health** pe ceas/telefon → istoricul de exerciții ar trebui să
   conțină sesiunea „Fotbal".
2. Sau verifică direct în **Health Connect → Date și acces → Exerciții**.

## Note tehnice / lucruri de ajustat
- **Versiuni biblioteci** (`app/build.gradle.kts`): Health Services
  `1.1.0-alpha05` și Health Connect `1.1.0-rc02` la data scrierii. Dacă Gradle nu le
  găsește, deschide *Project Structure → Suggestions* și ia ultimele versiuni;
  unele semnături de API se pot schimba între alpha-uri.
- **Sprinturi**: pragul e `SPRINT_SPEED_MPS = 6.0` (~21.6 km/h) în `MatchMetrics.kt` —
  reglează-l pentru nivelul tău.
- **Salvare la stop**: după Stop așteptăm 1.5 s ca Health Services să golească ultimele
  valori înainte de a scrie în Health Connect (vezi `MatchViewModel.stopMatch`).
- **HR în Health Connect**: momentan salvăm doar un eșantion (max). Pentru o curbă reală
  de puls, buffer-uiește probele per-secundă din callback și scrie-le ca serie în
  `HeartRateRecord.samples`.
```
