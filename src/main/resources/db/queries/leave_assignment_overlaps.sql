-- Demo scenario 2: employees whose APPROVED leave overlaps their project assignment.
-- Assignment dates are inclusive [assigned_from, assigned_to]; leave timestamps are [start, end).
-- :from_at / :to_at limit the search period as timestamps [from_at, to_at).
SELECT e.employee_id, e.employee_name,
       lt.leave_type_name,
       lr.leave_start_at, lr.leave_end_at,
       p.project_name, c.client_name, jr.job_role_name,
       ah.assigned_from, ah.assigned_to,
       ap.employee_name AS approver_name
FROM leave_request lr
JOIN leave_policy lp           ON lp.policy_id = lr.policy_id
JOIN leave_type lt             ON lt.leave_type_id = lp.leave_type_id
JOIN employee e                ON e.employee_id = lr.applicant_id
JOIN project_participation pp  ON pp.employee_id = lr.applicant_id
JOIN assignment_history ah     ON ah.participation_id = pp.participation_id
JOIN job_role jr               ON jr.job_role_id = ah.job_role_id
JOIN project p                 ON p.project_id = pp.project_id
JOIN client c                  ON c.client_id = p.client_id
LEFT JOIN employee ap          ON ap.employee_id = lr.processor_id
WHERE lr.request_status = 'APPROVED'
  AND CAST(lr.leave_start_at AS DATE) <= ah.assigned_to
  AND ah.assigned_from < lr.leave_end_at
  AND ah.assigned_from < :to_at
  AND ah.assigned_to >= CAST(:from_at AS DATE)
  AND lr.leave_start_at < :to_at
  AND lr.leave_end_at > :from_at
ORDER BY lr.leave_start_at, e.employee_id, p.project_name
