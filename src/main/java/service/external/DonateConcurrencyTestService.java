package service.external;

import lombok.RequiredArgsConstructor;
import model.domain.AppUser;
import model.domain.Donate;
import model.domain.Project;
import model.domain.Reward;
import model.dto.request.donate.CreateDonateRequest;
import model.dto.response.IdResponse;
import model.dto.response.test.DonateAttemptResult;
import model.dto.response.test.DonateConcurrencyTestResponse;
import repository.DonateRepository;
import repository.ProjectRepository;
import repository.RewardRepository;
import repository.UserRepository;
import service.BaseService;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * 후원하기 동시성 테스트 전용 서비스
 * 잔여 수량 1개인 리워드를 만들고 2명이 동시에 후원했을 때 한 명만 성공하는지 확인한다.
 * 테스트용 데이터는 실행할 때마다 새로 만들고 끝나면 지운다.
 */
@RequiredArgsConstructor
public class DonateConcurrencyTestService extends BaseService {
    private static final long INITIAL_REMAIN_QUANTITY = 1L;
    private static final int CONCURRENT_USERS = 2;
    private static final BigDecimal REWARD_PRICE = BigDecimal.valueOf(1000);
    private static final long TIMEOUT_SECONDS = 30;

    private final DonateService donateService;
    private final DonateRepository donateRepository;
    private final RewardRepository rewardRepository;
    private final ProjectRepository projectRepository;
    private final UserRepository userRepository;

    private record Fixture(Long makerId, List<Long> donorIds, Long projectId, Long rewardId) {
    }

    public DonateConcurrencyTestResponse run() {
        Fixture fixture = createFixture();
        DonateConcurrencyTestResponse.DonateConcurrencyTestResponseBuilder response;
        boolean cleanedUp;
        try {
            List<DonateAttemptResult> attempts = donateConcurrently(fixture);
            response = buildResponse(fixture, attempts);
        } finally {
            // 정리 실패가 테스트 결과를 가리지 않게 한다. 실패 여부는 응답의 cleanedUp으로 알 수 있다
            cleanedUp = cleanUpQuietly(fixture);
        }
        return response.cleanedUp(cleanedUp).build();
    }

    // 스레드가 시작하기 전에 커밋돼 있어야 하므로 별도 트랜잭션으로 만든다
    private Fixture createFixture() {
        return tx.execute(false, () -> {
            String suffix = UUID.randomUUID().toString().substring(0, 8);

            AppUser maker = userRepository.create(newUser("maker", suffix));
            List<Long> donorIds = new ArrayList<>();
            for (int i = 1; i <= CONCURRENT_USERS; i++) {
                donorIds.add(userRepository.create(newUser("donor" + i, suffix)).getId());
            }

            Project project = projectRepository.create(Project.builder()
                    .maker(maker)
                    .title("[동시성 테스트] " + suffix)
                    .text("후원 동시성 테스트용 프로젝트")
                    .purposeAmount(BigDecimal.valueOf(10000))
                    .endDate(LocalDateTime.now().plusDays(7))
                    .build());

            Reward reward = rewardRepository.create(Reward.builder()
                    .project(project)
                    .name("[동시성 테스트] 리워드")
                    .rewardPerAmount(REWARD_PRICE)
                    .maxQuantity(INITIAL_REMAIN_QUANTITY)
                    .remainQuantity(INITIAL_REMAIN_QUANTITY)
                    .provideDate(LocalDateTime.now().plusDays(14))
                    .build());

            return new Fixture(maker.getId(), donorIds, project.getId(), reward.getId());
        });
    }

    private AppUser newUser(String role, String suffix) {
        String key = "cc-test-" + role + "-" + suffix;
        return AppUser.builder()
                .name(key)
                .nickname(key)
                .email(key + "@test.local")
                .build();
    }

    // 모든 스레드가 준비된 뒤 한 번에 출발시켜 최대한 같은 시점에 후원 요청이 들어가게 한다
    private List<DonateAttemptResult> donateConcurrently(Fixture fixture) {
        ExecutorService executor = Executors.newFixedThreadPool(CONCURRENT_USERS);
        CountDownLatch ready = new CountDownLatch(CONCURRENT_USERS);
        CountDownLatch start = new CountDownLatch(1);

        try {
            List<Future<DonateAttemptResult>> futures = new ArrayList<>();
            for (Long donorId : fixture.donorIds()) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    return donate(donorId, fixture.rewardId());
                }));
            }

            ready.await(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            start.countDown();

            List<DonateAttemptResult> attempts = new ArrayList<>();
            for (int i = 0; i < futures.size(); i++) {
                attempts.add(await(futures.get(i), fixture.donorIds().get(i)));
            }
            return attempts;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("동시성 테스트가 중단됐습니다.", e);
        } finally {
            executor.shutdownNow();
        }
    }

    private DonateAttemptResult donate(Long donorId, Long rewardId) {
        long startedAt = System.nanoTime();
        try {
            IdResponse response = donateService.createDonate(
                    donorId, new CreateDonateRequest(donorId, rewardId, REWARD_PRICE, 1L));
            return DonateAttemptResult.builder()
                    .userId(donorId)
                    .success(true)
                    .donateId(response.getId())
                    .elapsedMs(elapsedMs(startedAt))
                    .build();
        } catch (Throwable e) {
            return failed(donorId, e, elapsedMs(startedAt));
        }
    }

    private DonateAttemptResult await(Future<DonateAttemptResult> future, Long donorId) throws InterruptedException {
        try {
            return future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            throw e;
        } catch (Exception e) {
            // 타임아웃 등 스레드 자체가 결과를 못 낸 경우
            future.cancel(true);
            return failed(donorId, e, null);
        }
    }

    private DonateAttemptResult failed(Long donorId, Throwable e, Long elapsedMs) {
        return DonateAttemptResult.builder()
                .userId(donorId)
                .success(false)
                .exception(e.getClass().getSimpleName())
                .message(e.getMessage())
                .elapsedMs(elapsedMs)
                .build();
    }

    private static long elapsedMs(long startedAt) {
        return (System.nanoTime() - startedAt) / 1_000_000;
    }

    private DonateConcurrencyTestResponse.DonateConcurrencyTestResponseBuilder buildResponse(
            Fixture fixture, List<DonateAttemptResult> attempts) {
        return tx.execute(true, () -> {
            Reward reward = rewardRepository.findById(fixture.rewardId()).orElseThrow();
            Project project = projectRepository.findById(fixture.projectId()).orElseThrow();
            int savedDonateCount = donateRepository.findByRewards(List.of(reward)).size();

            int successCount = (int) attempts.stream().filter(DonateAttemptResult::getSuccess).count();
            long remain = reward.getRemainQuantity();
            BigDecimal expectedAmount = REWARD_PRICE.multiply(BigDecimal.valueOf(INITIAL_REMAIN_QUANTITY));

            List<String> problems = new ArrayList<>();
            if (successCount != INITIAL_REMAIN_QUANTITY) {
                problems.add("성공한 후원이 " + successCount + "건입니다. (기대: " + INITIAL_REMAIN_QUANTITY + "건)");
            }
            if (remain != 0) {
                problems.add("잔여 수량이 " + remain + "개입니다. (기대: 0개)");
            }
            if (savedDonateCount != INITIAL_REMAIN_QUANTITY) {
                problems.add("저장된 후원 내역이 " + savedDonateCount + "건입니다. (기대: " + INITIAL_REMAIN_QUANTITY + "건)");
            }
            if (project.getDonateAmount().compareTo(expectedAmount) != 0) {
                problems.add("프로젝트 누적 후원 금액이 " + project.getDonateAmount().toPlainString()
                        + "원입니다. (기대: " + expectedAmount.toPlainString() + "원)");
            }

            boolean passed = problems.isEmpty();
            return DonateConcurrencyTestResponse.builder()
                    .passed(passed)
                    .summary(passed
                            ? "동시성 처리 정상: " + CONCURRENT_USERS + "명 중 1명만 후원에 성공했습니다."
                            : "동시성 처리 실패: " + String.join(" ", problems))
                    .initialRemainQuantity(INITIAL_REMAIN_QUANTITY)
                    .concurrentUsers(CONCURRENT_USERS)
                    .successCount(successCount)
                    .failCount(attempts.size() - successCount)
                    .finalRemainQuantity(remain)
                    .savedDonateCount(savedDonateCount)
                    .projectDonateAmount(project.getDonateAmount())
                    .attempts(attempts);
        });
    }

    // DONATE.reward_fk에는 ON DELETE가 없어서 후원 내역부터 지워야 한다
    private boolean cleanUpQuietly(Fixture fixture) {
        try {
            tx.run(() -> {
                rewardRepository.findById(fixture.rewardId()).ifPresent(reward -> {
                    for (Donate donate : donateRepository.findByRewards(List.of(reward))) {
                        donateRepository.delete(donate.getId());
                    }
                });
                rewardRepository.delete(fixture.rewardId());
                projectRepository.delete(fixture.projectId());
                fixture.donorIds().forEach(userRepository::delete);
                userRepository.delete(fixture.makerId());
            });
            return true;
        } catch (RuntimeException e) {
            System.err.println("[DonateConcurrencyTest] 테스트 데이터 정리 실패: " + e);
            return false;
        }
    }
}
