# DB는 PostgreSQL을 Docker로 실행한다

이 앱의 핵심은 날짜별 측정 기록과 그래프라서, 일별·주별 집계와 측정하지 않은 날 채우기(`date_trunc`, `generate_series`)가 쉽고 시간대 처리(`timestamptz`)가 깔끔한 PostgreSQL을 쓴다. 기록 항목이 어머니 피드백에 따라 바뀔 가능성이 커서 `jsonb`로 유연하게 담을 수 있는 점도 이유다. PC와 오라클 무료 서버(ARM)에서 같은 `docker-compose.yml`로 똑같이 실행하기 위해 Docker로 띄운다.

## Considered Options

- **MySQL**: 국내 채용 공고에서 가장 흔하고 이 규모에서는 기능상 문제가 없지만, 날짜 집계와 JSON 처리가 상대적으로 불편하다.
- **Oracle Autonomous Database (무료)**: 로컬에서 똑같이 띄우기 어렵고 오라클 클라우드에 묶인다.
- **DuckDB**: 프로그램에 내장되는 분석용 DB라 여러 사람이 동시에 쓰고 읽는 앱에는 맞지 않는다.
