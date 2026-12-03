-- Run once against company_attendance before using permanent employee deletion.
-- This allows historical rows to retain their snapshot identity after employee_id is set to NULL.
ALTER TABLE attendance_sessions MODIFY COLUMN employee_id BIGINT NULL;
ALTER TABLE expenses MODIFY COLUMN employee_id BIGINT NULL;
ALTER TABLE leave_requests MODIFY COLUMN employee_id BIGINT NULL;

-- Hibernate ddl-auto=update adds these snapshot columns from the entity mappings:
-- employee_id_snapshot, employee_name_snapshot, employee_department_snapshot
-- on attendance_sessions, expenses and leave_requests.
