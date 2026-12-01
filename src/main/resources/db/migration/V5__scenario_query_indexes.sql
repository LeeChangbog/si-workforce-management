-- Scenario 1: select projects for the registered client pairs.
CREATE INDEX idx_project_client ON project (client_id);

-- Scenario 2: look up a developer's project participations.
CREATE INDEX idx_participation_employee ON project_participation (employee_id);

-- Both scenarios: look up assignments by participation and date.
CREATE INDEX idx_assignment_participation_dates
    ON assignment_history (participation_id, assigned_from, assigned_to);

-- Scenario 2: skip approved leave that ended before the search period.
CREATE INDEX idx_leave_status_end_start
    ON leave_request (request_status, leave_end_at, leave_start_at);
