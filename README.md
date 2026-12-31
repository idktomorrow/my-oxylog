# My OxyLog

[![CI](https://github.com/idktomorrow/my-oxylog/actions/workflows/ci.yml/badge.svg)](https://github.com/idktomorrow/my-oxylog/actions/workflows/ci.yml)

어르신이 손가락형 산소포화도 측정기 화면을 사진으로 찍어 기록하고, 달력과 그래프로 다시 보는 가족용 PWA.
용어는 [GLOSSARY.md](GLOSSARY.md), 설계 결정은 [docs/adr/](docs/adr/)를 따른다.

## 구성

- `backend/` — Java 25, Spring Boot 4, Gradle, Flyway, PostgreSQL
- `frontend/` — React (Vite). 빌드 결과는 Spring Boot가 함께 서빙한다.
- `docker-compose.yml` — 앱 컨테이너 하나 + PostgreSQL 컨테이너 하나

## 구조

```mermaid
flowchart TB
    subgraph users["쓰는 사람"]
        direction LR
        pwa["어르신 휴대폰<br/>산소일기 PWA (React · 서비스 워커)"]
        adminpc["관리자 브라우저<br/>(앱 컴퓨터의 localhost:8080)"]
    end

    tunnel["HTTPS 공개 주소<br/>(지금은 Cloudflare 임시 터널)"]

    subgraph host["앱 컴퓨터 · docker compose"]
        direction LR
        app["app 컨테이너 · Spring Boot<br/>React 화면 + /api<br/>로그인 · 기록 · 사진 · 인식 · 달력/그래프<br/>알림 · 백업 · 관리자 · 체험"]
        db[("db 컨테이너<br/>PostgreSQL 18")]
        photos[("측정 사진 파일<br/>photo-data 볼륨")]
        app -->|"JDBC · Flyway"| db
        app --> photos
    end

    %% 외부 서비스
    drive["외부: 관리자 구글 드라이브<br/>매일 새벽 3시 zip 백업"]
    claude["외부: Claude API<br/>Haiku 5.5 · 사진 숫자 읽기"]
    push["외부: 웹 푸시 서비스<br/>안드로이드 Chrome은 FCM"]

    pwa -->|"HTTPS"| tunnel --> app
    adminpc --> app
    app --> drive
    app --> claude
    app -->|"기록 알림 · 보호자 알림 (암호화)"| push
    push -.->|"알림"| pwa
```

### 사진으로 기록하는 흐름

```mermaid
sequenceDiagram
    actor 어르신
    participant 앱 as PWA (휴대폰)
    participant 서버 as Spring Boot
    participant AI as Claude API
    participant DB as PostgreSQL

    어르신->>앱: 측정기 화면 사진 찍기
    앱->>서버: POST /api/photos (사진)
    서버->>서버: 위치 정보 지우고 줄여서 파일로 저장
    서버->>AI: 사진 (하루·한 달 한도 안에서만)
    AI-->>서버: SpO2 · 맥박 · PI
    서버-->>앱: 읽은 숫자
    어르신->>앱: 숫자 확인 · 고치기 · 메모
    앱->>서버: POST /api/readings
    서버->>DB: 기록 저장 (사진과 AI가 읽은 값도 함께)
    앱->>서버: 달력 · 그래프 보기
    서버-->>앱: 저장된 기록
```

앱은 판단하지 않는다: 측정값을 기록하고 보여 줄 뿐, 좋고 나쁨을 말하지 않는다. AI가 읽지 못하거나 한도를 넘으면 숫자를 직접 넣는다.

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
  건강 정보이므로 **이 폴더(볼륨)를 백업 대상에 넣는다**(아래 자동 백업이 DB와 함께 담는다). DB에는 파일 위치만 들어간다.
- 올렸지만 저장하지 않은 사진은 24시간 뒤 지워진다(`app.photo.unconfirmed-retention`).
- 인식 한도: 계정마다 하루(한국 시간 자정 기준) `RECOGNITION_DAILY_LIMIT`회(기본 30), 모든 계정을 합친 한 달(한국 시간 달력 기준) AI 비용
  `RECOGNITION_MONTHLY_BUDGET_USD`달러(기본 5)까지. 넘으면 AI를 부르지 않고 "오늘은 숫자를 직접 넣어 주세요"라고 안내한 뒤 사진을 붙인 채 직접 입력으로 넘어간다.
  비용은 저장된 토큰 사용량 × `app.quota.prices`의 모델별 가격으로 계산한다. **인식 모델을 바꾸면 그 모델 가격도 넣어야 한다**(가격이 없으면 인식이 멈춘다).
  계정별 하루 한도는 `quota.AccountDailyLimits.set(계정, 횟수)`(DB `account.recognition_daily_limit`, 비우면 기본값)로 정한다.
- 테스트는 실제 AI를 부르지 않는다(`FakeRecognizer`). 테스트 사진은 코드로 만든 합성 이미지다.

## 진료용 요약

병원 진료 때 보여 줄 한 묶음 요약. 어머니 앱은 "그래프 → 병원에 보여 줄 요약", 관리자는 "관리자 화면 → 계정의 진료용 요약"에서 연다.
기간은 1주·2주(기본)·4주. 기간 전체와 날짜별 최저·평균·최고, 산소·맥박 그래프, 기록 전체(상황·숨참·산소 착용·메모)를 담는다.
화면을 그대로 보여 주거나 "PDF로 저장 · 인쇄"(브라우저 인쇄 → PDF로 저장)로 A4 PDF를 만든다. 서버는 PDF를 만들지 않는다.
기준선이나 정상/비정상 표시는 넣지 않는다.

## 보호자 알림

관리자 화면의 "보호자 알림"을 켜면, 관리자가 만든 계정에 **어제 0시부터 기록이 하나도 없을 때** 낮 12시(한국 시간)에
관리자의 휴대폰·브라우저로 웹 푸시를 보낸다(예: 월요일이 마지막 기록이면 수요일 낮 12시). 기록이 들어올 때까지 하루 한 번 보내고,
서버가 12시에 꺼져 있었으면 그날 오후 9시 전까지 켜졌을 때 보낸다. 아직 기록이 하나도 없는 계정과 체험 계정은 보지 않는다.
기본은 꺼짐이고, 끄면 아무 알림도 가지 않는다. 기록이 왔는지만 보고 측정값은 판단하지 않는다.
관리자 폰에서 받으려면 그 폰의 홈 화면 앱(공개 주소)에서 관리자로 로그인해 켠다.

## 자동 백업

관리자 화면의 "자동 백업"에서 구글 드라이브를 연결하고 켜면, 매일 새벽 3시(한국 시간)에 앱 전체(모든 테이블과 사진)를
zip 파일 하나로 만들어 관리자의 구글 드라이브 "산소일기 백업" 폴더에 올린다. 컴퓨터가 꺼져 있어 3시를 놓치면, 켜진 뒤 매시
정각 확인에서 (마지막 성공이 25시간 넘게 지났으면) 바로 올린다. 실패하면 한 시간 뒤 다시 한다. 최근 `BACKUP_KEEP`개(기본 14)만 남긴다.
쓰지 않으려면 켜지 않으면 된다(기본은 꺼짐).

- 파일: `manifest.json`(형식, DB 스키마 버전, 만든 시각), `db/<테이블>.csv`(PostgreSQL `COPY`, 한 스냅숏), `photos/...`.
  백업 설정 자체(구글 토큰)는 넣지 않는다. 암호화하지 않으므로 드라이브 폴더를 다른 사람과 공유하지 않는다.
- 권한은 `drive.file`(이 앱이 만든 파일만 보고 쓸 수 있음)과 계정 주소 확인(`openid email`)뿐이다.

### 자동 백업 준비 (처음 한 번)

1. <https://console.cloud.google.com> 에서 프로젝트를 하나 만들고, "API 및 서비스 → 라이브러리"에서 **Google Drive API**를 사용 설정한다.
2. "Google 인증 플랫폼(OAuth 동의 화면)"에서 앱 이름과 이메일을 넣고, 대상은 **외부**로 한다.
3. "클라이언트"에서 OAuth 클라이언트를 만든다. 유형은 **웹 애플리케이션**, 승인된 리디렉션 URI는
   `http://localhost:8080/api/backup/google/callback`(포트를 바꿨다면 그 포트) 하나.
4. "대상"에서 **앱 게시(프로덕션으로 푸시)** 를 누른다. 테스트 상태로 두면 구글이 7일마다 연결을 끊는다.
   검수를 받지 않은 앱이라 연결할 때 "확인되지 않은 앱" 경고가 나올 수 있다. 내가 만든 앱이므로 "고급 → 이동"으로 진행한다.
5. 클라이언트 ID와 보안 비밀을 `.env`의 `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`에 넣고 `docker compose up -d`.
6. **이 컴퓨터에서** <http://localhost:8080> 을 열어 관리자로 로그인 → 관리자 화면 → "구글 드라이브 연결" → "자동 백업 켜기".
   (구글은 등록된 주소로만 돌려보내므로, 바뀌는 공개 주소에서는 연결할 수 없다. 켜고 끄기는 어디서든 된다.)

### 백업에서 되살리기

DB와 사진을 백업 시점으로 **모두 바꾼다**(지금 데이터는 사라진다). 백업을 만든 앱과 같은 버전(같은 DB 스키마 버전)으로 해야 한다.

```bash
docker compose stop app
docker compose run --rm -v "C:/경로/산소일기-백업-2026-01-15-0300.zip:/restore/backup.zip:ro" app --app.backup.restore-from=/restore/backup.zip
docker compose up -d
```

로그에 `RESTORE DONE`이 나오면 끝이다. `RESTORE FAILED`면 DB는 바뀌지 않았다(이유가 로그에 나온다).
새 컴퓨터라면 먼저 `docker compose up -d`로 한 번 띄워 DB를 만든 뒤 위 순서대로 한다.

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

화면 테스트와 검사 (경고도 실패로 친다):

```bash
cd frontend
npm run lint && npm test && npm run build
```

PR을 올리거나 master가 바뀌면 GitHub Actions(`.github/workflows/ci.yml`)가 위 두 가지를 그대로 돌린다.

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
- 화면 테스트(`frontend/src/*.test.ts(x)`)는 Vitest + Testing Library로, jsdom 위에서 화면을 그리고 사람이 하듯
  누르고 입력한다. 서버는 `src/test/fakeServer.ts`가 대신 답하고, 화면이 보낸 요청을 기록해 확인한다.
- 테스트 데이터는 모두 합성이다. 실제 측정 사진이나 건강 정보는 저장소에 넣지 않는다.
