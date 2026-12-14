package Scheduler;

import com.minihttp.core.inject.Container;
import com.minihttp.core.schedule.Schedule;
import lombok.extern.slf4j.Slf4j;
import service.internal.AdminProjectControlService;

import java.time.Duration;

@Slf4j
public final class ProjectScheduler {

    public static final String NAME = "close-expired-projects";


    public static final Schedule SCHEDULE =
            Schedule.fixedDelay(Duration.ofMinutes(1)).withInitialDelay(Duration.ofSeconds(10));

    private static volatile AdminProjectControlService projectService;

    private ProjectScheduler() {
    }


    public static void bind(Container container) {
        projectService = container.get(AdminProjectControlService.class);
    }

    public static void run() {
        try {
            int count = projectService.openReadyProject();
            if (count > 0) {
                log.info("Open {} projects", count);
            }

            count = projectService.closeExpiredProject();

            if (count > 0) {
                log.info("Closed {} expired projects", count);
            }
        } catch (Exception e) {
            log.error("Failed to schedule projects", e);
        }
    }
}
