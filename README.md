# My OxyLog

어르신이 손가락형 산소포화도 측정기 화면을 사진으로 찍어 기록하고, 달력과 그래프로 다시 보는 가족용 PWA.
용어는 [GLOSSARY.md](GLOSSARY.md), 설계 결정은 [docs/adr/](docs/adr/)를 따른다.

## 구성

- `backend/` — Java 25, Spring Boot 4, Gradle, Flyway, PostgreSQL
- `frontend/` — React (Vite). 빌드 결과는 Spring Boot가 함께 서빙한다.
- `docker-compose.yml` — 앱 컨테이너 하나 + PostgreSQL 컨테이너 하나

## 로컬에서 실행

필요한 것: Docker Desktop.

```bash
cp .env.example .env      # 값을 모두 바꾼다. .env는 커밋되지 않는다.
docker compose up --build
```

브라우저에서 <http://localhost:8080> 을 열고 `.env`의 `ADMIN_USERNAME` / `ADMIN_PASSWORD`로 로그인한다.
관리자 계정은 처음 시작할 때 없으면 만들어진다. 끄려면 `docker compose down` (DB까지 지우려면 `-v`).

## 사진 인식과 사진 보관

- 사진을 올리면 AI가 측정값을 읽는다(인식). 기본은 Claude Haiku 5.5이고, `.env`의 `ANTHROPIC_API_KEY`에 키를 넣어야 한다
  (Claude Console에서 만든다). 키가 없으면 사진은 저장되고 숫자는 직접 입력하게 된다.
- 인식 공급자는 `RECOGNITION_PROVIDER`로 고른다(지금은 `claude`만 있음). 새 공급자는 `recognition.Recognizer`를 구현해 `RecognitionConfig`에 등록한다.
- 사진은 EXIF(촬영 위치 등)를 지우고 검증용(약 200KB 이하)과 썸네일로 줄여 `PHOTO_DIR`(compose에서는 `photo-data` 볼륨)에 저장한다.
  건강 정보이므로 **이 폴더(볼륨)를 백업 대상에 넣는다.** DB에는 파일 위치만 들어간다.
- 올렸지만 저장하지 않은 사진은 24시간 뒤 지워진다(`app.photo.unconfirmed-retention`).
- 인식 한도: 계정마다 하루(한국 시간 자정 기준) `RECOGNITION_DAILY_LIMIT`회(기본 30), 모든 계정을 합친 한 달(한국 시간 달력 기준) AI 비용
  `RECOGNITION_MONTHLY_BUDGET_USD`달러(기본 5)까지. 넘으면 AI를 부르지 않고 "오늘은 숫자를 직접 넣어 주세요"라고 안내한 뒤 사진을 붙인 채 직접 입력으로 넘어간다.
  비용은 저장된 토큰 사용량 × `app.quota.prices`의 모델별 가격으로 계산한다. **인식 모델을 바꾸면 그 모델 가격도 넣어야 한다**(가격이 없으면 인식이 멈춘다).
  계정별 하루 한도는 `quota.AccountDailyLimits.set(계정, 횟수)`(DB `account.recognition_daily_limit`, 비우면 기본값)로 정한다.
- 테스트는 실제 AI를 부르지 않는다(`FakeRecognizer`). 테스트 사진은 코드로 만든 합성 이미지다.

## 체험 계정

- 포트폴리오를 보는 사람용. `.env`에서 `DEMO_ENABLED=true`로 켜면 로그인 화면에 "체험해 보기" 버튼이 생기고, 누르면 비밀번호 없이
  체험 계정(`DEMO_USERNAME`, 기본 `demo`)으로 들어간다. 이 계정은 비밀번호로는 들어갈 수 없다.
- 체험 계정은 모두가 함께 쓰는 계정 하나다. 기록은 코드(`demo.DemoReadings`)가 만든 가짜 값이고, 사진도 코드(`demo.DemoPhotos`)가 그린
  가짜 측정기 화면이다(위쪽에 노란 줄무늬). 저장소에 실제 기록이나 사진은 없다.
- 방문자는 기록을 고치거나 지울 수 있지만, 매일 밤 `DEMO_RESET_CRON`(기본 한국 시간 새벽 4시)에 처음 상태로 돌아간다. 관리자는
  `POST /api/admin/demo/reset`으로 바로 되돌릴 수 있다. 되돌려도 그날 쓴 인식 횟수는 그대로다(하루 `DEMO_DAILY_LIMIT`회, 기본 10).
- 체험 계정은 일반 사용자 권한이라 관리자 기능을 쓸 수 없고, 비밀번호를 바꾸는 기능도 없다.
- 함부로 쓰이지 않게: 같은 주소에서 체험 버튼은 한 시간에 10번까지, 사진은 하루 인식 횟수를 다 쓰면(AI가 답하지 못한 경우 포함)
  또는 체험 계정 사진이 60장이 되면 더 올릴 수 없다. 체험 로그인은 최근 200개만 남긴다. 이미 진짜 계정으로 로그인된 화면에서는
  체험 버튼이 그 로그인을 바꾸지 않는다. 리버스 프록시 뒤에서 돌리면 `SERVER_FORWARD_HEADERS_STRATEGY=native`를 설정해야
  방문자 주소로 센다.

## 개발

테스트 (Docker가 켜져 있어야 한다. Testcontainers가 PostgreSQL 컨테이너를 띄운다):

```bash
cd backend
./gradlew test
```

JDK 25가 없으면 Gradle이 알아서 내려받는다(실행에는 JDK 17 이상만 있으면 된다).

화면을 고치면서 볼 때:

```bash
docker compose up db                       # DB만 띄우기 (5432 포트를 쓰려면 compose에 ports 추가)
cd backend && ./gradlew bootRun            # :8080, DB_URL/DB_PASSWORD/ADMIN_* 환경 변수 필요
cd frontend && npm install && npm run dev  # :5173, /api 요청은 :8080으로 전달
```

## 홈 화면 설치(PWA)

- 설치에 필요한 파일은 `frontend/public/`에 있다: `manifest.webmanifest`, 아이콘 PNG, `sw.js`(서비스 워커).
- 서비스 워커는 화면 파일(페이지, 스크립트, 아이콘)만 보관한다. `/api/` 응답(측정 기록, 사진, 로그인)은 절대 보관하지 않는다.
- 설치는 HTTPS 또는 `localhost`에서만 된다. `npm run build` 후 Spring(:8080)으로 열어야 서비스 워커가 등록된다(개발 서버 :5173에서는 등록하지 않음).
- 아이콘을 바꾸려면 `frontend/scripts/generate-icons.py`를 고친 뒤 `cd frontend && python scripts/generate-icons.py`.

## 테스트 방식

- 테스트는 서버 HTTP API만 호출한다. `backend/src/test/java/com/myoxylog/support/IntegrationTest`를 상속하면
  실제 PostgreSQL(Testcontainers) 위에서 앱 전체가 뜨고, 테스트마다 DB와 시계가 초기화된다.
- 시각은 `java.time.Clock` 빈으로만 얻는다. 테스트에서는 `clock.advance(...)`로 시간을 움직인다.
- 테스트 데이터는 모두 합성이다. 실제 측정 사진이나 건강 정보는 저장소에 넣지 않는다.
