package com.het.docmind.service;

import com.het.docmind.entity.User;
import com.het.docmind.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class CustomUserDetailService implements UserDetailsService {

    private final UserRepository userRepository;

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {

        // This must be the own implementation.

        Optional<User> user = userRepository.findByUsername(username);

        return new CustomUserDetail(
                user.orElseGet(() -> {
                    throw new UsernameNotFoundException("Invalid username or password");
                })
        );

    }
}
