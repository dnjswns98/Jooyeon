package jooyeon.application.user.service;

import jooyeon.application.account.service.AccountService;
import jooyeon.application.user.dto.RegistRequestDto;
import jooyeon.application.user.dto.RegistResponseDto;
import jooyeon.application.user.entity.Users;
import jooyeon.application.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final AccountService accountService;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public RegistResponseDto regist(RegistRequestDto request) {
        if (userRepository.findByEmail(request.getEmail()).isPresent()) {
            throw new IllegalArgumentException("이미 사용 중인 이메일입니다.");
        }

        if (userRepository.findByNickname(request.getNickname()).isPresent()) {
            throw new IllegalArgumentException("이미 사용 중인 닉네임입니다.");
        }

        String encodedPw = passwordEncoder.encode(request.getPassword());

        Users user = Users.builder()
                .email(request.getEmail())
                .password(encodedPw)
                .nickname(request.getNickname())
                .build();

        Users saved = userRepository.save(user);

        // 계좌 개설
        accountService.createForUser(saved);

        return new RegistResponseDto(saved.getUserId(), saved.getEmail(), saved.getNickname());
    }

    public void deleteUser(Long id) {
        accountService.deleteForUser(id);
        userRepository.deleteById(id);
    }
}
