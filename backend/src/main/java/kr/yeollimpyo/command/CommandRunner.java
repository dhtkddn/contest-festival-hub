package kr.yeollimpyo.command;

import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import kr.yeollimpyo.importer.ImportReport;
import kr.yeollimpyo.importer.InitialDataImporter;
import kr.yeollimpyo.importer.publicdata.PublicFestivalImporter;
import kr.yeollimpyo.notification.application.DailyNotificationService;
import kr.yeollimpyo.sample.SampleDataService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * 웹 서버 대신 한 가지 일을 하고 끝나는 "명령 모드". 예:
 * {@code ./gradlew bootRun --args='--app.command=import-initial --spring.main.web-application-type=none'}
 */
@Component
@ConditionalOnProperty("app.command")
class CommandRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(CommandRunner.class);

    private final Environment env;
    private final InitialDataImporter importer;
    private final SampleDataService samples;
    private final PublicFestivalImporter festivals;
    private final ConfigurableApplicationContext context;
    private final DailyNotificationService notifications;
    private final Clock clock;

    CommandRunner(Environment env, InitialDataImporter importer, SampleDataService samples,
            PublicFestivalImporter festivals, ConfigurableApplicationContext context,
            DailyNotificationService notifications, Clock clock) {
        this.notifications = notifications;
        this.clock = clock;
        this.env = env;
        this.importer = importer;
        this.samples = samples;
        this.festivals = festivals;
        this.context = context;
    }

    @Override
    public void run(ApplicationArguments args) {
        String command = env.getRequiredProperty("app.command");
        int exitCode = 0;
        try {
            switch (command) {
                case "import-initial" -> {
                    Path dir = Path.of(env.getProperty("app.import.dir", "../data/initial"));
                    ImportReport report = importer.importAll(dir);
                    log.info("초기 데이터 가져오기 완료: {}", report.summary());
                }
                case "generate-samples" -> {
                    int count = env.getProperty("app.samples.count", Integer.class, 200);
                    long seed = env.getProperty("app.samples.seed", Long.class, 42L);
                    int festivalCount = env.getProperty("app.samples.festivals", Integer.class, 150);
                    log.info("견본 공모전 {}건, 견본 축제 {}건 추가", samples.generate(count, seed),
                            samples.generateFestivals(festivalCount, seed));
                }
                case "import-festivals" -> {
                    String file = env.getProperty("app.import.file");
                    if (file == null || file.isBlank()) {
                        throw new IllegalArgumentException("--app.import.file=<전국문화축제표준데이터 CSV 경로>가 필요합니다");
                    }
                    log.info("공공데이터 축제 가져오기 완료: {}", festivals.importFile(Path.of(file)).summary());
                }
                // 9시 발송이 실패했을 때 손으로 다시 돌린다. 이미 보낸 건은 다시 가지 않고, 밤에는 돌려도 보내지 않는다
                case "send-notifications" ->
                        log.info("찜 알림 실행 결과: {}", notifications.run(LocalDateTime.now(clock)));
                default -> throw new IllegalArgumentException("알 수 없는 명령: " + command
                        + " (import-initial, import-festivals, generate-samples, send-notifications)");
            }
        } catch (RuntimeException e) {
            log.error("명령 실패: {}", command, e);
            exitCode = 1;
        }
        int code = exitCode;
        System.exit(SpringApplication.exit(context, () -> code));
    }
}
