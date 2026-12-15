package com.coffee.ordering.service;

import com.coffee.ordering.common.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

@Service
public class ImageStorage {
    private final Path root;
    public ImageStorage(@Value("${app.upload-dir:./uploads}") String path) { root=Paths.get(path).toAbsolutePath().normalize(); }
    public Path root() { return root; }
    public String store(MultipartFile file) {
        if(file.isEmpty() || file.getSize()>5*1024*1024) bad("请选择不超过 5MB 的 PNG 或 JPEG 图片");
        String type=file.getContentType();
        if(!Set.of("image/png","image/jpeg").contains(type==null?"":type)) bad("仅支持 PNG 和 JPEG 图片");
        try(ImageInputStream stream=ImageIO.createImageInputStream(file.getInputStream())) {
            Iterator<ImageReader> readers=ImageIO.getImageReaders(stream);
            if(!readers.hasNext()) bad("图片内容无法识别");
            ImageReader reader=readers.next();
            try {
                reader.setInput(stream);
                String format=reader.getFormatName().toLowerCase(Locale.ROOT);
                if(!Set.of("png","jpeg","jpg").contains(format)) bad("图片格式不受支持");
                if(("png".equals(format) && !"image/png".equals(type)) || (!"png".equals(format) && !"image/jpeg".equals(type))) bad("图片内容与类型不一致");
                int width=reader.getWidth(0),height=reader.getHeight(0);
                if(width<1 || height<1 || width>6000 || height>6000 || (long)width*height>20000000) bad("图片分辨率过大");
                BufferedImage image=reader.read(0);
                String ext="png".equals(format)?"png":"jpg";
                String name=UUID.randomUUID().toString().replace("-","")+"."+ext;
                Files.createDirectories(root);
                Path target=root.resolve(name).normalize();
                if(!target.startsWith(root)) bad("图片保存路径不合法");
                // 重新编码去除原文件附带内容，绝不使用客户端文件名创建路径。
                if(!ImageIO.write(image,ext,target.toFile())) throw new IOException();
                return "/media/"+name;
            } finally { reader.dispose(); }
        } catch(IOException ex) { throw new BusinessException(HttpStatus.BAD_REQUEST,40004,"图片无法读取或保存，请重试"); }
    }
    private static void bad(String message) { throw new BusinessException(HttpStatus.BAD_REQUEST,40004,message); }
}
