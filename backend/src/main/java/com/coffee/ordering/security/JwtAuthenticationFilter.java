package com.coffee.ordering.security;

import com.coffee.ordering.common.ApiResponse;
import com.coffee.ordering.entity.Account;
import com.coffee.ordering.mapper.AccountMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.dao.DataAccessException;
import java.io.IOException;
import java.util.List;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtService tokens;
    private final AccountMapper accounts;
    private final ObjectMapper json;
    public JwtAuthenticationFilter(JwtService tokens, AccountMapper accounts, ObjectMapper json) {
        this.tokens = tokens; this.accounts = accounts; this.json = json;
    }
    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String header = req.getHeader("Authorization");
        if (header != null && !header.isBlank()) {
            try {
                if (!header.startsWith("Bearer ") || header.length() > 4096) throw new IllegalArgumentException();
                Jwt jwt = tokens.decode(header.substring(7));
                Account account = accounts.selectById(Long.parseLong(jwt.getSubject()));
                if (account == null || !Integer.valueOf(1).equals(account.getStatus())
                        || !account.getRole().equals(jwt.getClaimAsString("role"))) throw new IllegalArgumentException();
                var auth = new UsernamePasswordAuthenticationToken(account.getId(), null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + account.getRole())));
                SecurityContextHolder.getContext().setAuthentication(auth);
            } catch (JwtException | IllegalArgumentException ex) {
                SecurityContextHolder.clearContext();
                error(res, 401, 40100, "登录已失效，请重新登录"); return;
            } catch (DataAccessException ex) {
                error(res, 503, 50301, "数据库暂不可用"); return;
            }
        }
        chain.doFilter(req, res);
    }
    private void error(HttpServletResponse res, int status, int code, String message) throws IOException {
        res.setStatus(status); res.setContentType("application/json;charset=UTF-8");
        json.writeValue(res.getOutputStream(), ApiResponse.error(code, message));
    }
}
