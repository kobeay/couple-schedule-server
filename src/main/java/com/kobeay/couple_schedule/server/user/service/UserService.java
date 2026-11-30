package com.kobeay.couple_schedule.server.user.service;

import com.kobeay.couple_schedule.server.couple.entity.Couple;
import com.kobeay.couple_schedule.server.couple.repository.CoupleInvitationRepository;
import com.kobeay.couple_schedule.server.couple.repository.CoupleRepository;
import com.kobeay.couple_schedule.server.global.service.GcsService;
import com.kobeay.couple_schedule.server.schedule.repository.ScheduleRepository;
import com.kobeay.couple_schedule.server.user.dto.*;
import com.kobeay.couple_schedule.server.user.entity.LoginType;
import com.kobeay.couple_schedule.server.user.entity.RefreshToken;
import com.kobeay.couple_schedule.server.user.entity.User;
import com.kobeay.couple_schedule.server.global.jwt.JwtTokenProvider;
import com.kobeay.couple_schedule.server.global.jwt.RefreshTokenHasher;
import com.kobeay.couple_schedule.server.user.repository.RefreshTokenRepository;
import com.kobeay.couple_schedule.server.user.repository.UserRepository;
import com.kobeay.couple_schedule.server.user.util.InviteCodeGenerator;
import jakarta.transaction.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Optional;

@Service
public class UserService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final RefreshTokenRepository refreshTokenRepository;
    private final RefreshTokenHasher refreshTokenHasher;
    private final CoupleRepository coupleRepository;
    private final ScheduleRepository scheduleRepository;
    private final CoupleInvitationRepository coupleInvitationRepository;
    private final GcsService gcsService;

    public UserService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenProvider jwtTokenProvider,
            RefreshTokenRepository refreshTokenRepository,
            RefreshTokenHasher refreshTokenHasher,
            CoupleRepository coupleRepository,
            ScheduleRepository scheduleRepository,
            CoupleInvitationRepository coupleInvitationRepository,
            GcsService gcsService
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
        this.refreshTokenRepository = refreshTokenRepository;
        this.refreshTokenHasher = refreshTokenHasher;
        this.coupleRepository = coupleRepository;
        this.scheduleRepository = scheduleRepository;
        this.coupleInvitationRepository = coupleInvitationRepository;
        this.gcsService = gcsService;
    }

    public Optional<User> findByEmail(String email) {
        return userRepository.findByEmail(email);
    }

    public boolean existsByEmail(String email) {
        return userRepository.existsByEmail(email);
    }

    public void signup(SignUpRequest request) {
        if (!request.getPassword().equals(request.getPasswordConfirm())) {
            throw new IllegalArgumentException("비밀번호가 일치하지 않습니다.");
        }

        if (request.getPassword().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("비밀번호는 72바이트를 초과할 수 없습니다.");
        }

        if (userRepository.existsByEmail(request.getEmail())) {
            throw new IllegalArgumentException("이미 사용 중인 이메일입니다.");
        }

        String encodedPassword = passwordEncoder.encode(request.getPassword());

        String inviteCode;

        do {
            inviteCode = InviteCodeGenerator.generate();
        } while (userRepository.existsByInviteCode(inviteCode));

        User user = new User(
                request.getEmail(),
                encodedPassword,
                request.getNickname(),
                LoginType.LOCAL,
                inviteCode
        );

        userRepository.save(user);
    }

    public LoginResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new IllegalArgumentException("이메일 또는 비밀번호가 올바르지 않습니다."));

        // 원본 비밀번호와 암호화된 비밀번호가 일치하는가
        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw new IllegalArgumentException("이메일 또는 비밀번호가 올바르지 않습니다.");
        }

        String accessToken = jwtTokenProvider.createAccessToken(user.getId());
        String refreshToken = jwtTokenProvider.createRefreshToken(user.getId());
        String tokenHash = refreshTokenHasher.hash(refreshToken);

        // Refresh Token 만료 시각 추출
        Instant expiresAt = jwtTokenProvider.getExpiration(refreshToken);

        // Refresh Token DB 저장
        RefreshToken tokenEntity = new RefreshToken(user, tokenHash, expiresAt);
        refreshTokenRepository.save(tokenEntity);

        return new LoginResponse(accessToken, refreshToken);
    }

    @Transactional
    public LoginResponse refresh(RefreshRequest request) {
        // 1. Refresh Token 추출
        String refreshToken = request.getRefreshToken();

        // 2. JWT 유효성 검증
        if (!jwtTokenProvider.validateToken(refreshToken)) {
            throw new BadCredentialsException("유효하지 않은 Refresh Token입니다.");
        }

        // 3. Refresh Token 타입 확인
        if (!"refresh".equals(jwtTokenProvider.getTokenType(refreshToken))) {
            throw new BadCredentialsException("Refresh Token이 아닙니다.");
        }

        // 4. Refresh Token 해시 생성
        String tokenHash = refreshTokenHasher.hash(refreshToken);

        // 5. DB에서 Refresh Token 조회
        RefreshToken tokenEntity = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new BadCredentialsException("등록되지 않은 Refresh Token입니다."));

        // 6. DB에 저장된 만료 시각 확인
        if (!tokenEntity.getExpiresAt().isAfter(Instant.now())) {
            throw new BadCredentialsException("만료된 Refresh Token입니다.");
        }

        // 7. JWT의 사용자 ID와 DB의 사용자 ID 비교
        Long userId = jwtTokenProvider.getUserId(refreshToken);

        if (!tokenEntity.getUser().getId().equals(userId)) {
            throw new BadCredentialsException("Refresh Token 사용자 정보가 일치하지 않습니다.");
        }

        // 8. 새로운 AccessToken, Refresh Token 발급
        String newAccessToken = jwtTokenProvider.createAccessToken(userId);
        String newRefreshToken = jwtTokenProvider.createRefreshToken(userId);

        // 9. 새로운 Refresh Token 해시 및 만료 시각 추출
        String newTokenHash = refreshTokenHasher.hash(newRefreshToken);
        Instant newExpiresAt = jwtTokenProvider.getExpiration(newRefreshToken);

        // 10. 기존 Refresh Token 정보 교체
        tokenEntity.rotate(newTokenHash, newExpiresAt);

        // 11. 새로운 토큰 반환
        return new LoginResponse(newAccessToken, newRefreshToken);
    }

    @Transactional
    public void logout(RefreshRequest request) {
        // 1. Refresh Token 추출
        String refreshToken = request.getRefreshToken();

        // 2. JWT 유효성 검증
        if (!jwtTokenProvider.validateToken(refreshToken)) {
            throw new BadCredentialsException("유효하지 않은 Refresh Token입니다.");
        }

        // 3. Refresh Token 타입 확인
        if (!"refresh".equals(jwtTokenProvider.getTokenType(refreshToken))) {
            throw new BadCredentialsException("Refresh Token이 아닙니다.");
        }

        // 4. Refresh Token 해시 생성
        String tokenHash = refreshTokenHasher.hash(refreshToken);

        // 5. DB에서 Refresh Token 조회
        RefreshToken tokenEntity = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new BadCredentialsException("등록되지 않은 Refresh Token입니다."));

        // 6. JWT 사용자 ID와 DB 사용자 ID 비교
        Long userId = jwtTokenProvider.getUserId(refreshToken);

        if (!tokenEntity.getUser().getId().equals(userId)) {
            throw new BadCredentialsException("Refresh Token 사용자 정보가 일치하지 않습니다.");
        }

        // 7. DB에서 Refresh Token 삭제
        refreshTokenRepository.delete(tokenEntity);
    }

    public UserResponse getMyInfo(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다."));

        String profileImageUrl = null;

        if (user.getProfileImageObjectName() != null) {
            profileImageUrl = gcsService.generateSignedUrl(user.getProfileImageObjectName());
        }

        return new UserResponse(user.getId(), user.getEmail(), user.getNickname(), user.getInviteCode(), profileImageUrl);
    }

    @Transactional
    public void updateNickname(Long userId, UserNicknameUpdateRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 사용자입니다."));

        user.updateNickname(request.getNickname());
    }

    @Transactional
    public void deleteUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 사용자입니다."));

        Optional<Couple> couple = coupleRepository.findByUser1_IdOrUser2_Id(userId, userId);

        if (couple.isPresent()) {
            scheduleRepository.deleteByCoupleId(couple.get().getId());
        }

        scheduleRepository.deleteByUserId(userId);

        coupleInvitationRepository.deleteByUserId(userId);

        refreshTokenRepository.deleteByUserId(userId);

        if (couple.isPresent()) {
            coupleRepository.delete(couple.get());
            coupleRepository.flush();
        }

        String objectName = user.getProfileImageObjectName();

        if (objectName != null) {
            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            gcsService.delete(objectName);
                        }
                    }
            );
        }

        userRepository.delete(user);
    }

    @Transactional
    public void registerProfileImage(Long userId, MultipartFile file) throws IOException {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 사용자입니다."));

        if (user.getProfileImageObjectName() != null) {
            throw new IllegalArgumentException("이미 프로필 이미지가 등록되어 있습니다.");
        }

        validateProfileImage(file);

        String objectName = gcsService.upload(file);

        user.updateProfileImage(objectName);
    }

    @Transactional
    public void updateProfileImage(Long userId, MultipartFile file) throws IOException {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 사용자입니다."));

        String oldObjectName = user.getProfileImageObjectName();

        if (oldObjectName == null) {
            throw new IllegalArgumentException("등록된 프로필 이미지가 없습니다.");
        }

        validateProfileImage(file);

        String objectName = gcsService.upload(file);

        user.updateProfileImage(objectName);

        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        gcsService.delete(oldObjectName);
                    }
                }
        );
    }

    private void validateProfileImage(MultipartFile file) {
        if (file.isEmpty()) {
            throw new IllegalArgumentException(
                    "이미지 파일을 선택해 주세요."
            );
        }

        String contentType = file.getContentType();

        if (!"image/jpeg".equals(contentType)
                && !"image/png".equals(contentType)) {
            throw new IllegalArgumentException(
                    "JPG 또는 PNG 이미지 파일만 업로드할 수 있습니다."
            );
        }

        try (InputStream inputStream = file.getInputStream()) {
            if (ImageIO.read(inputStream) == null) {
                throw new IllegalArgumentException(
                        "유효하지 않은 이미지 파일입니다."
                );
            }
        } catch (IOException e) {
            throw new IllegalArgumentException(
                    "이미지 파일을 읽을 수 없습니다."
            );
        }
    }
}
