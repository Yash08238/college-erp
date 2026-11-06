-- Seed the six fixed application roles. The SUPER_ADMIN account itself is created at
-- startup from environment variables (see AdminSeeder) so that no password is committed.

INSERT INTO roles (code, name)
VALUES ('SUPER_ADMIN', 'Super Admin'),
       ('ADMISSION_OFFICER', 'Admission Officer'),
       ('TIMETABLE_COORDINATOR', 'Timetable Coordinator'),
       ('FACULTY', 'Faculty'),
       ('ACCOUNTS_STAFF', 'Accounts Staff'),
       ('STUDENT', 'Student');
