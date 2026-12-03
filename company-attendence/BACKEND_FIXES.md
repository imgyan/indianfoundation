# Backend reliability fixes (Vercel deployment)

This update targets the remaining production write-operation failures while preserving the existing login/session, dashboard, employee-edit, and expense read functionality.

- Removed pessimistic employee row locking from password-reset, employee permanent-delete, and attendance write paths. These locks were a likely source of database lock waits in the serverless deployment; the failed reset request's ~5 second duration was consistent with a lock wait.
- Password reset now uses a simple employee lookup followed by BCrypt encoding and a flushed save.
- Attendance check-in/check-out flush changes immediately, and check-in stores identity snapshots.
- Attendance/expense/leave employee-related repository queries now explicitly target `employee.id` using JPQL rather than relying on derived-property parsing.
- Permanent employee deletion flushes history snapshot updates before account deletion, then flushes the deletion, to preserve historical attendance, expense, and leave rows.
- Attendance response mapping now safely handles missing identity snapshots and a null legacy check-out type.

Build note: Maven could not be run in this environment because the Maven wrapper could not download Maven from Maven Central. Source syntax was checked for obvious Java parse errors, but this package is not locally build-verified.
