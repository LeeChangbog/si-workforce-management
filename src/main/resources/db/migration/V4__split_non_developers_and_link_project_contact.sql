-- 설계 발표 피드백 반영 (11/23 제출 스키마와 같은 구조로 맞춘다).
-- 1. 비개발직원을 부서 속성으로 묶지 않고 마케팅·경영관리·연구개발직원 서브타입으로 분리한다.
--    사원구분: DEV 개발, MKT 마케팅, MGMT 경영관리, RND 연구개발 (Total, Exclusive)
-- 2. 프로젝트마다 해당 발주처 소속 고객담당자 1명을 지정할 수 있다.
--    (발주처번호, 담당자번호) 복합 FK로 다른 발주처의 담당자는 지정할 수 없다.
-- 기존 데이터가 있는 DB에서도 적용되도록 데이터를 옮긴 뒤 구조를 바꾼다.

CREATE TABLE marketing_employee (
    employee_id VARCHAR(20) NOT NULL,
    marketing_channel VARCHAR(50) NOT NULL,
    CONSTRAINT pk_marketing_employee PRIMARY KEY (employee_id),
    CONSTRAINT fk_marketing_employee_employee FOREIGN KEY (employee_id)
        REFERENCES employee (employee_id)
);

CREATE TABLE management_employee (
    employee_id VARCHAR(20) NOT NULL,
    duty_area VARCHAR(50) NOT NULL,
    CONSTRAINT pk_management_employee PRIMARY KEY (employee_id),
    CONSTRAINT fk_management_employee_employee FOREIGN KEY (employee_id)
        REFERENCES employee (employee_id)
);

CREATE TABLE rnd_employee (
    employee_id VARCHAR(20) NOT NULL,
    research_field VARCHAR(100) NOT NULL,
    CONSTRAINT pk_rnd_employee PRIMARY KEY (employee_id),
    CONSTRAINT fk_rnd_employee_employee FOREIGN KEY (employee_id)
        REFERENCES employee (employee_id)
);

-- 기존 비개발직원 이동: 마케팅·연구개발 외 부서는 경영관리로 옮기고 원래 부서명을 담당업무에 남긴다.
INSERT INTO marketing_employee (employee_id, marketing_channel)
SELECT employee_id, '미지정' FROM non_developer WHERE department_name = '마케팅';

INSERT INTO rnd_employee (employee_id, research_field)
SELECT employee_id, '미지정' FROM non_developer WHERE department_name = '연구개발';

INSERT INTO management_employee (employee_id, duty_area)
SELECT employee_id, CASE WHEN department_name = '경영관리' THEN '미지정' ELSE department_name END
FROM non_developer WHERE department_name NOT IN ('마케팅', '연구개발');

ALTER TABLE employee DROP CONSTRAINT ck_employee_type;

UPDATE employee SET employee_type = 'MKT'
WHERE employee_id IN (SELECT employee_id FROM marketing_employee);
UPDATE employee SET employee_type = 'RND'
WHERE employee_id IN (SELECT employee_id FROM rnd_employee);
UPDATE employee SET employee_type = 'MGMT'
WHERE employee_type = 'NONDEV';

ALTER TABLE employee ADD CONSTRAINT ck_employee_type
    CHECK (employee_type IN ('DEV', 'MKT', 'MGMT', 'RND'));

DROP TABLE non_developer;

-- 프로젝트–고객담당자 연결. 기존 프로젝트의 담당자는 실제 매핑이 확보될 때까지 미지정으로 둔다.
ALTER TABLE client_contact ADD CONSTRAINT uk_client_contact_client UNIQUE (client_id, contact_id);

ALTER TABLE project ADD COLUMN contact_id BIGINT;

ALTER TABLE project ADD CONSTRAINT fk_project_contact FOREIGN KEY (client_id, contact_id)
    REFERENCES client_contact (client_id, contact_id);
