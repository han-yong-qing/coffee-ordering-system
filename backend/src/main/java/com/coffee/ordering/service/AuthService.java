package com.coffee.ordering.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.coffee.ordering.common.BusinessException;
import com.coffee.ordering.entity.Account;
import com.coffee.ordering.mapper.AccountMapper;
import com.coffee.ordering.security.JwtService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import java.util.Map;

@Service
public class AuthService {
    public record UserView(Long id, String nickname, String avatarUrl, String role) { }
    public record LoginView(String token, long expiresIn, UserView user) { }
    private final AccountMapper accounts;
    private final PasswordEncoder passwords;
    private final JwtService tokens;
    private final WechatClient wechat;
    private final boolean devEnabled;
    private final String dummyHash;
    public AuthService(AccountMapper accounts, PasswordEncoder passwords, JwtService tokens, WechatClient wechat,
                       @Value("${app.wechat.dev-login-enabled:false}") boolean devEnabled, Environment env) {
        this.accounts=accounts; this.passwords=passwords; this.tokens=tokens; this.wechat=wechat;
        this.devEnabled=devEnabled && env.acceptsProfiles(Profiles.of("dev")) && !env.acceptsProfiles(Profiles.of("prod"));
        this.dummyHash=passwords.encode(java.util.UUID.randomUUID().toString());
    }
    public LoginView adminLogin(String name, String password) {
        Account user=accounts.selectOne(new QueryWrapper<Account>().eq("username",name).eq("role","ADMIN"));
        boolean match=passwords.matches(password, user == null ? dummyHash : user.getPasswordHash());
        if (!match || user == null || !Integer.valueOf(1).equals(user.getStatus())) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED,40101,"账号或密码错误，或账号已停用");
        }
        return login(user);
    }
    public LoginView devLogin() {
        if (!devEnabled) throw new BusinessException(HttpStatus.NOT_FOUND,40400,"请求的资源不存在");
        // 固定映射，不能由调用方指定 userId/openid/role。
        Account user=accounts.selectOne(new QueryWrapper<Account>().eq("openid","dev_user_a").eq("role","USER"));
        if (user == null) throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE,50303,"缺少开发测试用户");
        return login(user);
    }
    public LoginView wxLogin(String code) {
        String openid=wechat.exchange(code);
        Account user=accounts.selectOne(new QueryWrapper<Account>().eq("openid",openid));
        if (user == null) {
            user=new Account(); user.setOpenid(openid); user.setNickname("咖啡爱好者"); user.setRole("USER"); user.setStatus(1);
            try { accounts.insert(user); }
            catch (DuplicateKeyException ex) { user=accounts.selectOne(new QueryWrapper<Account>().eq("openid",openid)); }
        }
        if (user == null || !"USER".equals(user.getRole())) throw new BusinessException(HttpStatus.UNAUTHORIZED,40101,"用户不可用");
        return login(user);
    }
    private LoginView login(Account user) {
        if (!Integer.valueOf(1).equals(user.getStatus())) throw new BusinessException(HttpStatus.UNAUTHORIZED,40101,"账号已停用");
        return new LoginView(tokens.issue(user),tokens.lifetime(),view(user));
    }
    public UserView me(long id) {
        Account user=accounts.selectById(id);
        if (user == null || !Integer.valueOf(1).equals(user.getStatus())) throw new BusinessException(HttpStatus.UNAUTHORIZED,40100,"登录已失效");
        return view(user);
    }
    private UserView view(Account user) { return new UserView(user.getId(),user.getNickname(),user.getAvatarUrl(),user.getRole()); }
    public Map<String,Boolean> options() { return Map.of("devLoginEnabled",devEnabled,"wechatConfigured",wechat.configured()); }
}
