# SI Workforce Management

데이터베이스설계 수업의 SI 기업 사원·프로젝트·평가·휴가·경쟁 발주처 정보 차단벽 프로젝트입니다. IntelliJ IDEA에서 열어 실행할 수 있는 Spring Boot 기반을 제공합니다.

## 현재 구현

- Spring Boot 4.1.2, Java 21 호환 소스, Gradle Wrapper
- Spring MVC + Thymeleaf 한국어 홈 화면
- JdbcTemplate으로 사원·프로젝트·평가·휴가 신청 집계 및 프로젝트·발주처 조인 조회
- Flyway V1~V5: 업무 테이블 28개, PK·FK·UK·CHECK. 사원 유형은 개발·마케팅·경영관리·연구개발로 구분합니다.
- 외부경력은 개발·비개발 공통 사원에 연결하며, 기존 DB는 V3 마이그레이션으로 FK를 변경
- 경쟁 발주처의 동일 개발자 동시 투입 탐지 SQL, 선택 적재 데모(경쟁 3쌍·위반 3건), ERD
- 로컬 H2 개발 설정, PostgreSQL 운영 설정, Dockerfile·Compose 및 GitHub Actions

사원 로그인은 DB에 저장된 BCrypt 비밀번호와 사원 권한을 사용합니다. 경쟁 위반과 투입 중 휴가 조회 화면은 경영진만 열 수 있습니다. 회원가입, 업무별 CRUD, 휴가 승인·차감, 투입 등록 시 사전 경고는 후속 범위입니다.

## IntelliJ에서 실행

1. 이 폴더를 IntelliJ IDEA의 **Open**으로 열고 Gradle 프로젝트를 불러옵니다.
2. Project SDK와 Gradle JVM을 JDK 21 이상으로 지정합니다. 빌드 결과는 Java 21을 대상으로 합니다.
3. `kr.ac.dbdesign.workforce.WorkforceApplication`을 실행합니다.
4. <http://localhost:8080>을 엽니다. 기본 `dev` 프로필은 메모리 H2를 사용하며 앱을 종료하면 업무 데이터가 사라집니다.

PowerShell에서도 실행할 수 있습니다. `JAVA_HOME`에 설치된 JDK 경로가 필요합니다.

```powershell
.\gradlew.bat bootRun
```

## 테스트와 패키징

```powershell
.\gradlew.bat test bootJar
```

테스트는 고아 FK, 로그인·참여 중복, 양수 연차 부여분, 평가상세 복합 PK, 휴가 처리자 선택성, 개발·비개발 사원의 외부경력 등록 및 경쟁 관계 제약·기간 경계·정상 겹침 허용·데모 위반 3건을 확인합니다. GitHub Actions는 PostgreSQL 17에서도 실제 마이그레이션, HTTP 기동, 정보 차단벽 데모 SQL과 탐지 결과, 개발·비개발 사원의 외부경력 등록을 확인합니다.

정보 차단벽 데모 실행과 성능 실험은 [대표 시나리오](docs/scenarios/client-competition.md)를 참고합니다. 요청에 따라 V1에 테이블을 추가했으므로 새 DB 기준입니다. 이전 V1을 적용한 영속 DB는 Flyway checksum 불일치가 발생하며 별도 업그레이드 마이그레이션이 필요합니다.

## PostgreSQL 연결과 배포 준비

IntelliJ 실행 설정에 다음 환경변수를 지정하면 외부 PostgreSQL에 연결할 수 있습니다.

```text
SPRING_PROFILES_ACTIVE=prod
DB_URL=jdbc:postgresql://localhost:5432/workforce
DB_USERNAME=workforce
DB_PASSWORD=실제_DB_비밀번호
PORT=8080
```

DB와 앱을 Docker로 함께 실행하려면 `.env.example`을 `.env`로 복사하고 비밀번호를 바꾼 뒤 실행합니다.

```powershell
Copy-Item .env.example .env
docker compose up --build -d
```

앱이 시작되면 <http://localhost:8080/actuator/health>에서 상태가 `UP`인지 확인합니다.
기본 DB 계정 `workforce`를 사용하는 새 시연 DB에서 아래 명령을 한 번 실행합니다.

```powershell
docker compose exec -T db psql -U workforce -d workforce -v ON_ERROR_STOP=1 -f /demo/workforce_seed.sql
```

<http://localhost:8080>의 대시보드에서 적재 결과를 확인합니다. PostgreSQL 데이터는 Docker 볼륨에 저장되므로 컨테이너를 다시 시작해도 유지됩니다.

서버의 컨테이너 실행 환경과 PostgreSQL이 있으면 같은 이미지를 배포할 수 있습니다. 외부 서버 배포는 진행하지 않았습니다. 외부 배포 시 HTTPS와 계정 발급·회수 절차를 구성하세요.

## PostgreSQL 과제 시연 데이터

Flyway V1~V5가 적용된 빈 시연용 PostgreSQL DB에서 다음 SQL을 실행합니다. 기존 업무 데이터가 있으면 중단하며, 기준 코드만 있는 DB에 한 트랜잭션으로 적재합니다.

```powershell
psql -h 127.0.0.1 -p 5432 -U workforce -d workforce -v ON_ERROR_STOP=1 -f src/main/resources/db/demo/workforce_seed.sql
```

- 직원 100명 중 개발직원 70명, 비개발직원 30명입니다. 비개발직원은 마케팅·경영관리·연구개발 각 10명입니다.
- 2025년 11월부터 2026년 10월까지 착수일 기준 월 10건씩, 총 120개 프로젝트입니다. 발주처 20곳에 고객담당자 2명씩을 두고 프로젝트당 개발직원 6명을 배정합니다.
- 보고까지 가능한 종료 프로젝트의 PM을 제외한 각 참여자에게 고객·PM·동료 평가를 넣습니다. 평가마다 업무수행과 커뮤니케이션 항목을 기록합니다.
- 2026년 1월 1일 기준으로 전 직원에게 연차를 1회 부여합니다. 시연용 사내 정책은 기본 15일에 만 3년 근속부터 2년마다 1일씩 가산하며, 최대 25일로 제한합니다. 1일은 480분입니다.
- 시연 쿼리에서 정보 차단벽 위반 3건을 조회할 수 있습니다. 별도의 소규모 `client_competition_demo.sql`은 다른 빈 DB에 사용합니다.

## 시연용 경영진 로그인

1. PostgreSQL에 시연 데이터를 먼저 적재합니다.
2. 기존 프로필에 `demo-login`을 추가합니다. Docker Compose에서는 로컬 `.env`에 `SPRING_PROFILES_ACTIVE=prod,demo-login`과 `WORKFORCE_DEMO_PASSWORD`를 설정하고 `docker compose up -d app`을 실행합니다. IntelliJ에서는 같은 환경변수를 실행 설정에 넣고 앱을 재시작합니다.
3. `/login`에서 `demo081`과 설정한 비밀번호로 로그인합니다. 비밀번호는 최소 12자, UTF-8 최대 72바이트입니다. 활성화 후 환경변수에서 비밀번호와 `demo-login` 프로필을 제거하고 앱을 재시작해도 로그인은 유지됩니다.

앱은 가상 사번 `DEMO081`의 초기 비밀번호 표시값을 BCrypt 해시로 한 번만 바꿉니다. 팀원마다 자신의 로컬 DB와 비밀번호를 사용합니다.

V3에서 올린 DB의 기존 프로젝트 담당자는 미지정(NULL)으로 남습니다. 팀이 실제 매핑을 확정하면 해당 발주처 소속 고객담당자를 지정할 수 있습니다. 신규 시연 프로젝트에는 담당자를 적재합니다.

## 설계 자료

제출용 전체 속성 통합 PNG·상세 PNG와 프로젝트·데이터베이스 정의서 Excel은 [제출 자료 폴더](outputs/db-design-submission/)에 있습니다. 정의서의 조명·조원 칸은 제출 전 실제 팀 정보로 입력하세요.

- [요구사항과 구현 범위](docs/requirements-mapping.md)
- [시스템 구조](docs/architecture.md)
- [실행·배포 설정](docs/deployment.md)
- [확정 데이터 모델](docs/model/schema.json)
- [업무 규칙과 구현 책임](docs/model/business-rules.md)
- [ERD 자료](docs/erd/)
- [정보 차단벽 대표 시나리오·성능 실험](docs/scenarios/client-competition.md)

원본 강의 PDF·조 요구사항 엑셀·설치 파일·실제 인사정보·로컬 비밀번호는 이 저장소에 포함하지 않습니다.
