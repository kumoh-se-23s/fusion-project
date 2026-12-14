package Scheduler;

import com.minihttp.core.inject.Container;
import com.minihttp.core.schedule.Schedule;
import com.minihttp.log.MiniHttpLogging;
import service.internal.AdminProjectControlService;

import java.time.Duration;


public final class ProjectScheduler {

    private static final System.Logger LOGGER =
            MiniHttpLogging.logger(MiniHttpLogging.SCHEDULER);

    public static final String NAME = "projects-state-scheduler";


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
                LOGGER.log(System.Logger.Level.INFO, "Opened {0} projects", count);
            }

            count = projectService.closeExpiredProject();

            if (count > 0) {
                LOGGER.log(System.Logger.Level.INFO, "Closed {0} expired projects", count);
            }
        } catch (Exception e) {
            LOGGER.log(System.Logger.Level.ERROR, "Failed to schedule projects", e);
        }
    }
}
