package Scheduler;

import com.minihttp.core.inject.Container;
import com.minihttp.core.schedule.Schedule;
import lombok.extern.slf4j.Slf4j;
import service.internal.AdminProjectControlService;

import java.time.Duration;

@Slf4j
public final class ProjectExpiredScheduler {

    public static final String NAME = "close-expired-projects";

    // 10초 뒤 첫 실행(서비스 연결을 기다림), 이후 작업이 끝난 뒤 1시간마다
    public static final Schedule SCHEDULE =
            Schedule.fixedDelay(Duration.ofHours(1)).withInitialDelay(Duration.ofSeconds(10));

    private static volatile AdminProjectControlService projectService;

    private ProjectExpiredScheduler() {
    }

    /** 서버 시작 시 컨테이너에서 서비스를 꺼내 둔다 */
    public static void bind(Container container) {
        projectService = container.get(AdminProjectControlService.class);
    }

    public static void run() {
        try {
            int count = projectService.closeExpiredProject();
            if (count > 0) {
                log.info("Closed {} expired project(s)", count);
            }
        } catch (Exception e) {
            log.error("Failed to close expired projects", e);
        }
    }
}
