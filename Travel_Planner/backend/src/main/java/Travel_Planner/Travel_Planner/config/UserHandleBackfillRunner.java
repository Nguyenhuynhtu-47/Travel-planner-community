package Travel_Planner.Travel_Planner.config;

import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.service.UserHandleService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
@Order(1)
public class UserHandleBackfillRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(UserHandleBackfillRunner.class);

    private final UserRepository userRepository;
    private final UserHandleService userHandleService;
    @Value("${app.user-handle.backfill.enabled:false}")
    private boolean backfillEnabled;

    public UserHandleBackfillRunner(UserRepository userRepository,
                                    UserHandleService userHandleService) {
        this.userRepository = userRepository;
        this.userHandleService = userHandleService;
    }

    public boolean isBackfillEnabled() {
        return backfillEnabled;
    }

    public void setBackfillEnabled(boolean backfillEnabled) {
        this.backfillEnabled = backfillEnabled;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!backfillEnabled) {
            log.info("User handle data backfill is disabled; no database work performed.");
            return;
        }
        ensureSchemaAndBackfill();
    }

    public void ensureSchemaAndBackfill() {
        backfillUsers();
    }

    private void backfillUsers() {
        List<User> usersNeedingHandle = userRepository.findUsersNeedingHandle();
        if (usersNeedingHandle.isEmpty()) {
            return;
        }

        log.info("--- [UserHandleBackfill] Found {} account(s) without public handle. Backfilling safe unique handles... ---", usersNeedingHandle.size());
        for (User user : usersNeedingHandle) {
            String generatedHandle = userHandleService.generateUniqueHandle(user.getFullName(), user.getUserId());
            user.setHandle(generatedHandle);
            userRepository.save(user);
            log.info("Backfilled missing user handle for user ID {}.", user.getUserId());
        }
        log.info("--- [UserHandleBackfill] Successfully backfilled {} handle(s). ---", usersNeedingHandle.size());
    }

}
