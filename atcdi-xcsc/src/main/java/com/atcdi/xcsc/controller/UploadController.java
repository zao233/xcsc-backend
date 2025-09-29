package com.atcdi.xcsc.controller;

import com.atcdi.common.core.domain.AjaxResult;
import com.atcdi.xcsc.service.ISectionService;
import com.atcdi.xcsc.service.IUploadService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;


@RestController
@RequestMapping("/xcsc")
public class UploadController {

    @Autowired
    private IUploadService uploadService;

    /**
     * 上传图片
     */
    @PostMapping("/upload")
    public AjaxResult minIo(MultipartFile multipartFile){

        // 检查multipartFile是否为空
        if (multipartFile == null || multipartFile.isEmpty()) {
            return AjaxResult.error("文件为空，无法处理。");
        }

        // 获取原始文件名（包含扩展名，如"test.png"）
        String originalFilename = multipartFile.getOriginalFilename();
        // 额外校验：防止原始文件名为空的极端情况
        if (originalFilename == null || originalFilename.trim().isEmpty()) {
            return AjaxResult.error("文件名称无效。");
        }

        try(InputStream inputStream = multipartFile.getInputStream()) {  // 将MultipartFile转换为InputStream
            // 上传到MinIO服务器
            // 这里的文件名可以生成随机的名称，防止重复
            String url = uploadService.uploadImgFile("testjpg", originalFilename, inputStream);
            return AjaxResult.success(url);
        } catch (IOException e) {
            // 处理异常，可能是getInputStream()失败
            return AjaxResult.error("获取InputStream失败：" + e.getMessage());
        }
    }
}