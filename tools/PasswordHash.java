import java.io.Console;
import java.util.Arrays;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

// 交互读取，密码不放入命令行；运行方式见部署说明。
class PasswordHash {
    public static void main(String[] args) {
        Console console=System.console();
        if(console==null) throw new IllegalStateException("请在交互终端运行密码散列工具");
        char[] first=console.readPassword("New administrator password: ");
        char[] second=console.readPassword("Confirm password: ");
        try {
            if(first.length<12||!Arrays.equals(first,second)) throw new IllegalArgumentException("至少12字符且两次输入一致");
            String password=new String(first);
            if(password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72) throw new IllegalArgumentException("BCrypt 密码不超过72字节");
            System.out.println(new BCryptPasswordEncoder().encode(password));
        } finally {Arrays.fill(first,'\0');Arrays.fill(second,'\0');}
    }
}
