package kr.yeollimpyo.member.application;

import java.time.Duration;
import java.util.List;
import kr.yeollimpyo.common.error.ApiException;
import kr.yeollimpyo.common.error.BadRequestException;
import kr.yeollimpyo.common.ratelimit.RateLimiter;
import kr.yeollimpyo.contest.domain.SchoolLevel;
import kr.yeollimpyo.member.infra.MemberRepository;
import kr.yeollimpyo.member.infra.MemberRepository.MemberRow;
import kr.yeollimpyo.region.application.RegionDirectory;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 내 정보 보기·고치기, 탈퇴. 항상 토큰의 회원 번호로만 대상을 정한다. */
@Service
public class MemberService {

    public static final int NICKNAME_MIN = 2;
    public static final int NICKNAME_MAX = 12;
    static final int MAX_INTEREST_CATEGORIES = 20;

    public record Me(long id, String email, @Nullable String nickname, @Nullable SchoolLevel schoolLevel,
                     List<Long> interestCategoryIds, List<String> interestRegionCodes) {}

    private final MemberRepository members;
    private final RegionDirectory regions;
    private final RefreshTokenStore refreshTokens;
    private final PasswordEncoder passwords;
    private final RateLimiter rateLimiter;

    public MemberService(MemberRepository members, RegionDirectory regions, RefreshTokenStore refreshTokens,
                         PasswordEncoder passwords, RateLimiter rateLimiter) {
        this.rateLimiter = rateLimiter;
        this.members = members;
        this.regions = regions;
        this.refreshTokens = refreshTokens;
        this.passwords = passwords;
    }

    public Me me(long memberId) {
        MemberRow member = require(memberId);
        String level = members.schoolLevel(memberId);
        return new Me(member.id(), member.email(), member.nickname(),
                level == null ? null : SchoolLevel.valueOf(level),
                members.interestCategoryIds(memberId), members.interestRegionCodes(memberId));
    }

    @Transactional
    public Me update(long memberId, @Nullable String nickname, @Nullable SchoolLevel schoolLevel,
                     List<Long> categoryIds, List<String> regionCodes) {
        require(memberId);
        String name = nickname == null || nickname.isBlank() ? null : nickname.strip();
        if (name != null && (name.length() < NICKNAME_MIN || name.length() > NICKNAME_MAX)) {
            throw new BadRequestException("닉네임은 %d~%d자로 정해 주세요.".formatted(NICKNAME_MIN, NICKNAME_MAX));
        }
        List<Long> categories = categoryIds.stream().distinct().toList();
        if (categories.size() > MAX_INTEREST_CATEGORIES) {
            throw new BadRequestException("관심 분야는 %d개까지 고를 수 있어요.".formatted(MAX_INTEREST_CATEGORIES));
        }
        if (members.countCategories(categories) != categories.size()) {
            throw new BadRequestException("없는 분야가 들어 있어요.");
        }
        List<String> codes = regionCodes.stream().distinct().toList();
        if (!codes.stream().allMatch(regions::isSido)) {
            throw new BadRequestException("관심 지역은 시도 단위로 골라 주세요.");
        }
        members.replaceProfile(memberId, name, schoolLevel == null ? null : schoolLevel.name(), categories, codes);
        return me(memberId);
    }

    /** 탈퇴: 비밀번호를 다시 확인하고 회원과 딸린 개인 정보를 바로 지운다(브리프 4.1절). */
    @Transactional
    public void withdraw(long memberId, String password) {
        MemberRow member = require(memberId);
        // 훔친 액세스 토큰으로 비밀번호를 맞혀 보는 것을 막는다
        rateLimiter.check("withdraw", String.valueOf(memberId), 5, Duration.ofMinutes(10));
        if (!passwords.matches(password, member.passwordHash())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "PASSWORD_MISMATCH", "비밀번호가 맞지 않아요.");
        }
        members.delete(memberId);
        refreshTokens.revokeAll(memberId);
    }

    /** 토큰은 아직 유효한데 회원이 없어진 경우(탈퇴 직후)는 로그인 안 한 것으로 본다. */
    private MemberRow require(long memberId) {
        return members.findById(memberId).orElseThrow(() -> ApiException.unauthorized("로그인이 필요해요."));
    }
}
