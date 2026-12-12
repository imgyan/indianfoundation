package com.attendance.service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.attendance.entity.AttendanceSession;
import com.attendance.entity.Employee;
import com.attendance.entity.Notification;
import com.attendance.repository.EmployeeRepository;
import com.attendance.repository.NotificationRepository;

@Service
public class NotificationService {

    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    private final NotificationRepository notificationRepository;
    private final EmployeeRepository employeeRepository;

    public NotificationService(
            NotificationRepository notificationRepository,
            EmployeeRepository employeeRepository) {
        this.notificationRepository = notificationRepository;
        this.employeeRepository = employeeRepository;
    }

    private Employee getLoggedInEmployee(String loginId) {
        return employeeRepository
                .findByEmployeeIdOrUsername(loginId, loginId)
                .filter(Employee::isActive)
                .orElseThrow(() ->
                        new RuntimeException("Employee account not found or inactive."));
    }

    private Notification create(
            Employee recipient,
            String type,
            String title,
            String message,
            String referenceType,
            Long referenceId,
            String dedupeKey) {

        Notification notification = new Notification();
        notification.setEmployee(recipient);
        notification.setEmployeeIdSnapshot(recipient.getEmployeeId());
        notification.setEmployeeNameSnapshot(recipient.getName());
        notification.setType(type);
        notification.setTitle(title);
        notification.setMessage(message);
        notification.setReferenceType(referenceType);
        notification.setReferenceId(referenceId);
        notification.setDedupeKey(dedupeKey);

        return notificationRepository.save(notification);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getMyNotifications(String loginId) {
        Employee employee = getLoggedInEmployee(loginId);

        return notificationRepository
                .findByEmployee_IdOrderByCreatedAtDesc(employee.getId())
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public long getUnreadCount(String loginId) {
        Employee employee = getLoggedInEmployee(loginId);
        return notificationRepository.countByEmployee_IdAndReadAtIsNull(employee.getId());
    }

    @Transactional
    public void markAsRead(String loginId, Long notificationId) {
        Employee employee = getLoggedInEmployee(loginId);

        Notification notification = notificationRepository
                .findByIdAndEmployee_Id(notificationId, employee.getId())
                .orElseThrow(() -> new RuntimeException("Notification not found."));

        if (notification.getReadAt() == null) {
            notification.setReadAt(LocalDateTime.now(INDIA));
            notificationRepository.save(notification);
        }
    }

    @Transactional
    public int markAllAsRead(String loginId) {
        Employee employee = getLoggedInEmployee(loginId);
        LocalDateTime now = LocalDateTime.now(INDIA);

        List<Notification> unread = notificationRepository
                .findByEmployee_IdOrderByCreatedAtDesc(employee.getId())
                .stream()
                .filter(notification -> notification.getReadAt() == null)
                .toList();

        unread.forEach(notification -> notification.setReadAt(now));
        notificationRepository.saveAll(unread);

        return unread.size();
    }

    /**
     * Preserve notification history while removing the employee foreign key.
     * Employee identity snapshots remain available after permanent deletion.
     */
    @Transactional
    public int detachEmployeeNotifications(Long employeeId) {
        List<Notification> notifications =
                notificationRepository.findByEmployee_IdOrderByCreatedAtDesc(employeeId);

        for (Notification notification : notifications) {
            notification.setEmployee(null);
        }

        notificationRepository.saveAll(notifications);
        notificationRepository.flush();
        return notifications.size();
    }

    @Transactional
    public int publishAnnouncement(String title, String message) {
        return publishAnnouncement(title, message, null);
    }

    @Transactional
    public int publishAnnouncement(String title, String message, Long recipientEmployeeId) {
        if (title == null || title.isBlank() || title.trim().length() > 180) {
            throw new RuntimeException("Announcement title is required and must be at most 180 characters.");
        }

        if (message == null || message.isBlank() || message.trim().length() > 2000) {
            throw new RuntimeException("Announcement message is required and must be at most 2000 characters.");
        }

        List<Employee> recipients;
        if (recipientEmployeeId == null) {
            recipients = employeeRepository.findByActiveTrue().stream()
                    .filter(employee -> "EMPLOYEE".equalsIgnoreCase(employee.getRole()))
                    .toList();
        } else {
            Employee recipient = employeeRepository.findById(recipientEmployeeId)
                    .filter(Employee::isActive)
                    .filter(employee -> "EMPLOYEE".equalsIgnoreCase(employee.getRole()))
                    .orElseThrow(() -> new RuntimeException(
                            "Selected employee was not found, is inactive, or is not an employee account."));
            recipients = List.of(recipient);
        }

        for (Employee employee : recipients) {
            create(
                    employee,
                    "ANNOUNCEMENT",
                    title.trim(),
                    message.trim(),
                    "ANNOUNCEMENT",
                    null,
                    null
            );
        }

        return recipients.size();
    }

    @Transactional
    public int notifyAdminSubmission(
            Employee submitter,
            String requestType,
            Long referenceId,
            String summary) {

        if (submitter == null || referenceId == null) {
            return 0;
        }

        String normalizedType = requestType == null
                ? ""
                : requestType.trim().toUpperCase();

        if (!"LEAVE".equals(normalizedType) && !"EXPENSE".equals(normalizedType)) {
            throw new IllegalArgumentException("Unsupported notification request type.");
        }

        String title = normalizedType.equals("LEAVE")
                ? "New leave request"
                : "New expense claim";

        String message = submitter.getName() + " (" + submitter.getEmployeeId()
                + ") submitted " + (normalizedType.equals("LEAVE") ? "a leave request" : "an expense claim");

        if (summary != null && !summary.isBlank()) {
            message += ": " + summary.trim();
        }

        int count = 0;
        for (Employee admin : employeeRepository.findByRole("ADMIN")) {
            if (admin.isActive()) {
                create(
                        admin,
                        normalizedType + "_SUBMITTED",
                        title,
                        message,
                        normalizedType,
                        referenceId,
                        null
                );
                count++;
            }
        }
        return count;
    }

    @Transactional
    public void notifyDecision(
            Employee recipient,
            String requestType,
            Long referenceId,
            String decision,
            String remarks) {

        if (recipient == null || !recipient.isActive()) {
            return;
        }

        String normalizedType = requestType == null
                ? ""
                : requestType.trim().toUpperCase();

        String normalizedDecision = decision == null
                ? ""
                : decision.trim().toUpperCase();

        if (!("LEAVE".equals(normalizedType) || "EXPENSE".equals(normalizedType))) {
            throw new IllegalArgumentException("Unsupported notification request type.");
        }

        if (!("APPROVED".equals(normalizedDecision) || "REJECTED".equals(normalizedDecision))) {
            throw new IllegalArgumentException("Unsupported notification decision.");
        }

        String title = normalizedType.equals("LEAVE")
                ? "Leave request " + normalizedDecision.toLowerCase()
                : "Expense request " + normalizedDecision.toLowerCase();

        String message = title + ".";
        if (remarks != null && !remarks.isBlank()) {
            message += " Admin remarks: " + remarks.trim();
        }

        create(
                recipient,
                normalizedType + "_" + normalizedDecision,
                title,
                message,
                normalizedType,
                referenceId,
                null
        );
    }

    @Transactional
    public int notifyFileWorkflowAdmins(
            Employee submitter,
            String requestType,
            Long referenceId,
            String summary) {

        if (submitter == null || referenceId == null) {
            return 0;
        }

        int count = 0;
        for (Employee admin : employeeRepository.findByRole("ADMIN")) {
            if (admin == null || !admin.isActive()) {
                continue;
            }

            String dedupeKey = "FILE_WORKFLOW_ADMIN:"
                    + requestType + ":" + referenceId + ":" + admin.getId();

            if (notificationRepository.existsByDedupeKey(dedupeKey)) {
                continue;
            }

            create(
                    admin,
                    "FILE_WORKFLOW",
                    "Employee file action requires review",
                    submitter.getName() + " (" + submitter.getEmployeeId()
                            + "): " + summary,
                    "FILE_WORKFLOW",
                    referenceId,
                    dedupeKey
            );
            count++;
        }
        return count;
    }

    @Transactional
    public void notifyFileWorkflowEmployee(
            Employee recipient,
            String title,
            String message,
            String referenceType,
            Long referenceId) {

        if (recipient == null || !recipient.isActive()) {
            return;
        }

        create(
                recipient,
                "FILE_WORKFLOW",
                title,
                message,
                referenceType,
                referenceId,
                null
        );
    }

    @Transactional
    public boolean notifyMissingRequiredDocument(
            Employee recipient,
            String category,
            String categoryLabel,
            String weekKey) {

        if (recipient == null || !recipient.isActive()
                || category == null || weekKey == null) {
            return false;
        }

        String dedupeKey = "MISSING_DOCUMENT:"
                + recipient.getId() + ":" + category + ":" + weekKey;

        if (notificationRepository.existsByDedupeKey(dedupeKey)) {
            return false;
        }

        create(
                recipient,
                "MISSING_DOCUMENT",
                "Required document missing",
                "Please upload your required " + categoryLabel
                        + " document. Open My Documents to request upload permission "
                        + "and submit the document for verification.",
                "DOCUMENT_CHECKLIST",
                null,
                dedupeKey
        );
        return true;
    }

    @Transactional
    public boolean notifyMissingCheckout(AttendanceSession session) {
        if (session == null || !session.isCurrentlyWorking()
                || session.getCheckIn() == null) {
            return false;
        }

        // Enforce the eight-hour threshold here as well as in the scheduler.
        LocalDateTime reminderCutoff = LocalDateTime.now(INDIA).minusHours(8);
        if (session.getCheckIn().isAfter(reminderCutoff)) {
            return false;
        }

        Employee recipient = session.getEmployee();
        if (recipient == null || !recipient.isActive()) {
            return false;
        }

        String dedupeKey = "MISSING_CHECKOUT:" + session.getId();

        if (notificationRepository.existsByDedupeKey(dedupeKey)) {
            return false;
        }

        create(
                recipient,
                "MISSING_CHECKOUT",
                "Missing check-out reminder",
                "Your attendance session has been open for 8 hours. Please check out if you have finished work.",
                "ATTENDANCE",
                session.getId(),
                dedupeKey
        );

        return true;
    }

    @Transactional
    public void notifyTaskAssigned(Employee recipient, Long taskId, String taskTitle) {
        if (recipient == null || !recipient.isActive()) {
            return;
        }

        create(
                recipient,
                "TASK_ASSIGNED",
                "New task assigned",
                "You have been assigned a task: " + taskTitle,
                "TASK",
                taskId,
                null
        );
    }

    @Transactional
    public void notifySalaryStructureEffective(String employeeId, Long structureId) {
        notifySalaryEvent(employeeId, "SALARY_STRUCTURE_EFFECTIVE",
                "Salary details now effective",
                "Your scheduled salary structure is now effective. View your Salary Details.",
                "SALARY_STRUCTURE", structureId,
                "salary-structure-effective:" + structureId);
    }

    public void notifySalaryStructureCreated(String employeeId, Long structureId) {
        notifySalaryEvent(employeeId, "SALARY_STRUCTURE_CREATED",
                "Salary details updated",
                "Your salary structure has been created or updated.",
                "SALARY_STRUCTURE", structureId,
                "salary-structure:" + structureId);
    }

    @Transactional
    public void notifySalaryRevisionScheduled(
            String employeeId, Long revisionId, java.time.LocalDate effectiveFrom) {
        notifySalaryEvent(employeeId, "SALARY_REVISION_SCHEDULED",
                "Salary revision scheduled",
                "A salary revision has been scheduled to take effect on "
                        + effectiveFrom + ". Your current salary remains unchanged until then.",
                "SALARY_REVISION", revisionId,
                "salary-revision-scheduled:" + revisionId);
    }

    @Transactional
    public void notifySalaryRevisionEffective(String employeeId, Long revisionId) {
        notifySalaryEvent(employeeId, "SALARY_REVISION_EFFECTIVE",
                "Salary revision now effective",
                "Your scheduled salary revision is now effective. View your Salary Details.",
                "SALARY_REVISION", revisionId,
                "salary-revision-effective:" + revisionId);
    }

    @Transactional
    public void notifySalaryRevised(String employeeId, Long revisionId) {
        notifySalaryEvent(employeeId, "SALARY_REVISED",
                "Salary revised",
                "Your salary has been revised. View your Salary Details for information.",
                "SALARY_REVISION", revisionId,
                "salary-revision:" + revisionId);
    }

    @Transactional
    public void notifyPayslipIssued(String employeeId, Long payslipId, boolean correction) {
        notifySalaryEvent(employeeId,
                correction ? "PAYSLIP_CORRECTED" : "PAYSLIP_ISSUED",
                correction ? "Corrected payslip issued" : "New payslip available",
                correction
                        ? "A corrected payslip has been issued and is available to view."
                        : "Your monthly payslip is now available to view and download.",
                "PAYSLIP", payslipId,
                "payslip-issued:" + payslipId);
    }

    @Transactional
    public void notifyPayslipVoided(String employeeId, Long payslipId) {
        notifySalaryEvent(employeeId, "PAYSLIP_VOIDED",
                "Payslip voided",
                "A previously issued payslip has been voided. Contact the administrator if you need details.",
                "PAYSLIP_VOID", payslipId,
                "payslip-voided:" + payslipId);
    }

    private void notifySalaryEvent(
            String employeeId,
            String type,
            String title,
            String message,
            String referenceType,
            Long referenceId,
            String dedupeKey) {

        if (employeeId == null || employeeId.isBlank() || referenceId == null) {
            return;
        }

        Employee recipient = employeeRepository
                .findByEmployeeIdOrUsername(employeeId, employeeId)
                .filter(Employee::isActive)
                .orElse(null);

        if (recipient == null || notificationRepository.existsByDedupeKey(dedupeKey)) {
            return;
        }

        create(recipient, type, title, message, referenceType, referenceId, dedupeKey);
    }

    private Map<String, Object> toResponse(Notification notification) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", notification.getId());
        result.put("type", notification.getType());
        result.put("title", notification.getTitle());
        result.put("message", notification.getMessage());
        result.put("referenceType", notification.getReferenceType());
        result.put("referenceId", notification.getReferenceId());
        result.put("createdAt", notification.getCreatedAt());
        result.put("readAt", notification.getReadAt());
        result.put("read", notification.getReadAt() != null);
        return result;
    }
}
