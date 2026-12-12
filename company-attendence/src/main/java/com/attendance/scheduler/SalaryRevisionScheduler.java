package com.attendance.scheduler;

import com.attendance.service.SalaryManagementService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.logging.Logger;

@Component
public class SalaryRevisionScheduler {

    private static final Logger LOGGER =
            Logger.getLogger(SalaryRevisionScheduler.class.getName());

    private final SalaryManagementService salaryManagementService;

    public SalaryRevisionScheduler(
            SalaryManagementService salaryManagementService) {
        this.salaryManagementService = salaryManagementService;
    }

    @Scheduled(cron = "0 5 0 * * *", zone = "Asia/Kolkata")
    public void activateDueSalaryRevisions() {
        int activated =
                salaryManagementService.activateDueScheduledStructures();

        if (activated > 0) {
            LOGGER.info("Activated " + activated
                    + " scheduled salary structure(s).");
        }
    }
}
