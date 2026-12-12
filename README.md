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
