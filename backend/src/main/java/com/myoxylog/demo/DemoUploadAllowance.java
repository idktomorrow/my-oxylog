package com.myoxylog.demo;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.myoxylog.auth.CurrentUser;
import com.myoxylog.config.ClockConfig;
import com.myoxylog.photo.StoredPhotos;
import com.myoxylog.photo.UploadAllowance;
import com.myoxylog.recognition.RecognitionLimits;
import com.myoxylog.recognition.Recognitions;

/**
 * Anyone can enter the demo account, so its uploads stop once its daily recognitions are used (even
 * when the AI could not answer), when a recognition limit is reached, or when it holds
 * {@code app.demo.max-photos} photos. Real accounts are never limited here.
 */
@Component
class DemoUploadAllowance implements UploadAllowance {

    static final String USED_UP = "체험 계정은 오늘 사진을 더 올릴 수 없어요. 숫자를 직접 넣어 볼 수 있어요.";
    static final String FULL = "체험 계정에 사진이 가득 찼어요. 숫자를 직접 넣어 볼 수 있어요.";

    private final DemoProperties properties;
    private final Recognitions recognitions;
    private final RecognitionLimits limits;
    private final StoredPhotos photos;
    private final Clock clock;

    DemoUploadAllowance(DemoProperties properties, Recognitions recognitions, RecognitionLimits limits,
                        StoredPhotos photos, Clock clock) {
        this.properties = properties;
        this.recognitions = recognitions;
        this.limits = limits;
        this.photos = photos;
        this.clock = clock;
    }

    @Override
    public Optional<String> refusal(CurrentUser user) {
        if (!user.demo()) {
            return Optional.empty();
        }
        var startOfToday = LocalDate.ofInstant(clock.instant(), ClockConfig.KOREA).atStartOfDay(ClockConfig.KOREA)
                .toInstant();
        if (limits.reached(user.accountId()).isPresent()
                || recognitions.attemptsSince(user.accountId(), startOfToday) >= properties.dailyLimit()) {
            return Optional.of(USED_UP);
        }
        if (photos.countOf(user.accountId()) >= properties.maxPhotos()) {
            return Optional.of(FULL);
        }
        return Optional.empty();
    }
}
