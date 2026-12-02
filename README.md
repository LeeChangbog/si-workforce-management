# SI Workforce Management

데이터베이스설계 수업의 SI 기업 사원·프로젝트·평가·휴가·경쟁 발주처 정보 차단벽 프로젝트입니다. IntelliJ IDEA에서 열어 실행할 수 있는 Spring Boot 기반을 제공합니다.

## 팀원용 로컬 시연 실행

GitHub에서 최신 ``main``을 내려받고, Docker Desktop을 실행한 다음 저장소 폴더에서 아래 순서로 진행합니다.

### 1. 저장소 받기

처음 내려받을 때는 다음 명령을 실행합니다. 이미 받은 팀원은 저장소에서 ``main``의 최신 변경을 받습니다.

```powershell
git clone https://github.com/LeeChangbog/si-workforce-management.git
cd si-workforce-management
```

이미 저장소가 있는 경우 다음 명령을 실행합니다.

```powershell
git switch main
git pull --ff-only origin main
```

### 2. PostgreSQL과 웹 서버 시작

처음 실행할 때 아래 명령으로 로컬 ``.env``를 만듭니다. 기존 ``.env``가 있다면 현재 파일을 사용합니다.

```powershell
Copy-Item .env.example .env
```

``.env``에서 ``DB_PASSWORD``를 자기 PC의 PostgreSQL에 사용할 비밀번호로 바꿉니다.
``DB_USERNAME=workforce``은 그대로 두고 웹 로그인 설정은 4단계에서 추가합니다.

```powershell
docker compose up --build -d
```

[서버 상태](http://localhost:8080/actuator/health)가 ``UP``이면 테이블 생성이 완료된 상태입니다.
PC에서 포트가 이미 사용 중이면 ``.env``의 ``APP_PORT`` 또는 ``DB_PORT``를 사용 가능한 값으로 바꿉니다.
``APP_PORT``를 바꾼 경우 아래 주소의 ``8080``도 같은 값으로 바꿉니다.

### 3. 팀 공통 시연 데이터 적재

새 시연 DB에서 아래 명령을 한 번 실행합니다. 이미 같은 시연 데이터를 적재했다면 4단계로 넘어갑니다.

```powershell
docker compose exec -T db psql -U workforce -d workforce -v ON_ERROR_STOP=1 -f /demo/workforce_seed.sql
```

### 4. 공통 시연 계정 활성화 및 로그인

``.env``에 아래 두 줄을 추가합니다. 모든 팀원이 같은 비밀번호로 로그인하려면 팀에서 별도로 전달받은 **동일한 시연 전용 비밀번호**를 넣습니다. PostgreSQL용 ``DB_PASSWORD``는 팀원별로 달라도 됩니다.

```dotenv
SPRING_PROFILES_ACTIVE=prod,demo-login
WORKFORCE_DEMO_PASSWORD=팀에서_공유한_시연용_비밀번호로_교체
```

비밀번호는 최소 12자, UTF-8 최대 72바이트입니다. 아래 명령으로 앱 설정을 반영한 후 [로그인 화면](http://localhost:8080/login)에서 아이디 ``demo081``과 공통 시연 비밀번호를 입력합니다.

```powershell
docker compose up -d app
```

계정 활성화는 최초 한 번만 이루어집니다. 이미 활성화한 계정은 환경변수 값을 바꿔도 기존 웹 비밀번호를 사용합니다. 로그인 확인 후 ``.env``에서 위 두 줄을 지우고 ``docker compose up -d app``으로 다시 시작해도 로그인할 수 있습니다. IntelliJ로 실행할 때는 적재 후 실행 설정에 동일한 두 환경변수를 지정합니다.

### 5. 시연 결과 확인

- [대시보드](http://localhost:8080/)에서 직원 100명과 프로젝트 120건을 확인합니다.
- [정보 차단벽](http://localhost:8080/scenarios/competition)에서 **조회**를 눌러 위반 3건을 확인합니다.
- [휴가 중 투입](http://localhost:8080/scenarios/leave)에서 기본 기간인 2026년 1월로 **조회**하면 9건이 표시됩니다.
- 두 시나리오 메뉴의 **성능 향상 전·후** 화면에서 조회 후 SQL과 실행계획을 펼쳐볼 수 있습니다.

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

Docker로 팀 시연 환경을 처음 구성하는 경우 [팀원용 로컬 시연 실행](#팀원용-로컬-시연-실행)을 따릅니다.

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
