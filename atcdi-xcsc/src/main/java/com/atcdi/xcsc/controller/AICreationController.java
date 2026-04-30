package com.atcdi.xcsc.controller;

import cn.hutool.http.HttpUtil;
import com.atcdi.common.core.domain.AjaxResult;
import com.atcdi.xcsc.domain.video.VideoAssetSearchRequest;
import com.atcdi.xcsc.domain.video.VideoShotDto;
import com.atcdi.xcsc.domain.video.VideoStoryboardRequest;
import com.atcdi.xcsc.service.IVideoCreationService;
import com.atcdi.xcsc.service.impl.MinioSysFileServiceImpl;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;


@RestController
@RequestMapping("/ai")
public class AICreationController {

    @Value("${ai.image.doubao-seedream-4-5-251128}")
    private String imageApiUrl;

    @Autowired
    private MinioSysFileServiceImpl minioSysFileService;

    @Autowired
    private IVideoCreationService videoCreationService;

    @GetMapping("/generate-image")
    public Map<String, Object> generate(
            @RequestParam String prompt,
            @RequestParam String size,
            // 新增：支持接收多个参考图URL，英文逗号分隔，非必传
            @RequestParam(required = false) String image
    ) {
        Map<String, Object> result = new HashMap<>();
        try {
            // 1. 构造请求参数
            Map<String, Object> params = new HashMap<>();
            params.put("prompt", prompt);
            params.put("size", size);

            // 只有传入了参考图才添加参数
            if (image != null && !image.trim().isEmpty()) {
                params.put("image", image);
            }

            // 2. 转发GET请求到Python接口
            // imageApiUrl 就是你的 http://xxx/generate_image
            String response = HttpUtil.get(imageApiUrl, params);
            result = cn.hutool.json.JSONUtil.toBean(response, Map.class);
            System.out.println("中转结果：" + response);

        } catch (Exception e) {
            result.put("code", -1);
            result.put("message", "failed");
            result.put("error", "中转失败：" + e.getMessage());
        }
        return result;
    }

    /**
     * 上传图片到MinIO
     *
     * @param file 图片文件
     * @param filePath 文件路径（可选，默认为ai-images）
     * @return 上传结果，包含图片访问URL
     */
    @PostMapping("/upload-image")
    public AjaxResult uploadImage(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "filePath", required = false, defaultValue = "reference") String filePath
    ) {
        try {
            // 验证文件是否为空
            if (file == null || file.isEmpty()) {
                return AjaxResult.error("请选择要上传的图片");
            }

            // 验证文件类型（只允许图片）
            String contentType = file.getContentType();
            if (contentType == null || !contentType.startsWith("image/")) {
                return AjaxResult.error("只支持上传图片文件");
            }

            // 获取默认桶名（从配置中读取）
            String bucketName = "image-generate"; // 可根据实际配置调整

            // 调用MinIO上传服务
            String imageUrl = minioSysFileService.upload(file, filePath, bucketName);

            // 返回成功结果
            Map<String, Object> data = new HashMap<>();
            data.put("url", imageUrl);
            data.put("fileName", file.getOriginalFilename());
            data.put("fileSize", file.getSize());

            return AjaxResult.success("图片上传成功", data);

        } catch (Exception e) {
            e.printStackTrace();
            return AjaxResult.error("图片上传失败：" + e.getMessage());
        }
    }

    @PostMapping("/video/storyboard")
    public AjaxResult generateVideoStoryboard(@RequestBody VideoStoryboardRequest request) {
        if (request == null || request.getScript() == null || request.getScript().trim().isEmpty()) {
            return AjaxResult.error("script不能为空");
        }
        List<VideoShotDto> shots = videoCreationService.generateStoryboard(request);
        Map<String, Object> data = new HashMap<>();
        data.put("shots", shots);
        return AjaxResult.success("分镜生成成功", data);
    }

    @PostMapping("/video/search-assets")
    public AjaxResult searchVideoAssets(@RequestBody VideoAssetSearchRequest request) {
        if (request == null || request.getShots() == null || request.getShots().isEmpty()) {
            return AjaxResult.error("shots不能为空");
        }
        List<VideoShotDto> shots = videoCreationService.searchAssets(request);
        Map<String, Object> data = new HashMap<>();
        data.put("shots", shots);
        return AjaxResult.success("素材匹配成功", data);
    }
}
