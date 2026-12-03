# Updates in this revision

## Implemented
- Refreshed dashboard visual system with a cleaner modern corporate look and responsive styling.
- Added administrator employee password reset action. Admin supplies a temporary password (minimum 8 characters); it is stored using the existing BCrypt encoder.
- Added employee selection and sort controls to the company attendance report: all employees or one employee, newest first, oldest first, or employee name A–Z.
- Added Casual Leave validation: one half-day or up to three consecutive full days per request. Half-day is limited to a single-day Casual Leave request.
- Added a persisted `halfDay` field to leave requests. With `spring.jpa.hibernate.ddl-auto=update`, Hibernate should add the column on application startup.

## Biometric note
The supplied application had an empty biometric package and no biometric vendor SDK or WebAuthn implementation. This revision does not fake biometric verification or trust a client-side flag. See `BIOMETRIC_SETUP.md` for the secure WebAuthn / fingerprint-terminal integration required before biometric attendance can be enabled.

## Build verification
The dashboard JavaScript was syntax-checked with Node.js. A Maven package build could not be run in this environment because the Maven wrapper distribution was not available locally and the environment could not download it. Run `./mvnw clean package` (or `mvn clean package`) in an environment with Maven repository access before deployment.
