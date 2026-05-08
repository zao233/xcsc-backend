package com.atcdi.xcsc.controller;

import cn.hutool.http.HttpUtil;
import cn.hutool.json.JSONUtil;
import com.atcdi.common.annotation.Anonymous;
import com.atcdi.common.core.domain.AjaxResult;
import com.atcdi.xcsc.domain.video.VideoAssetSearchRequest;
import com.atcdi.xcsc.domain.video.VideoComposeRequest;
import com.atcdi.xcsc.domain.video.VideoComposeTaskDto;
import com.atcdi.xcsc.domain.video.VideoCreationResult;
import com.atcdi.xcsc.domain.video.VideoShotDto;
import com.atcdi.xcsc.domain.video.VideoStoryboardRequest;
import com.atcdi.xcsc.service.IVideoCreationService;
import com.atcdi.xcsc.service.impl.MinioSysFileServiceImpl;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
            @RequestParam(required = false) String image
    ) {
        Map<String, Object> result = new HashMap<>();
        try {
            Map<String, Object> params = new HashMap<>();
            params.put("prompt", prompt);
            params.put("size", size);
            if (image != null && !image.trim().isEmpty()) {
                params.put("image", image);
            }
            String response = HttpUtil.get(imageApiUrl, params);
            result = JSONUtil.toBean(response, Map.class);
        } catch (Exception e) {
            result.put("code", -1);
            result.put("message", "failed");
            result.put("error", e.getMessage());
        }
        return result;
    }

    @PostMapping("/upload-image")
    public AjaxResult uploadImage(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "filePath", required = false, defaultValue = "reference") String filePath
    ) {
        try {
            if (file == null || file.isEmpty()) {
                return AjaxResult.error("please select an image");
            }
            String contentType = file.getContentType();
            if (contentType == null || !contentType.startsWith("image/")) {
                return AjaxResult.error("only image files are supported");
            }

            String bucketName = "image-generate";
            String imageUrl = minioSysFileService.upload(file, filePath, bucketName);

            Map<String, Object> data = new HashMap<>();
            data.put("url", imageUrl);
            data.put("fileName", file.getOriginalFilename());
            data.put("fileSize", file.getSize());
            return AjaxResult.success("image uploaded", data);
        } catch (Exception e) {
            return AjaxResult.error("image upload failed: " + e.getMessage());
        }
    }

    @PostMapping("/video/storyboard")
    @Anonymous
    public AjaxResult generateVideoStoryboard(@RequestBody VideoStoryboardRequest request) {
        if (request == null || request.getScript() == null || request.getScript().trim().isEmpty()) {
            return AjaxResult.error("script cannot be empty");
        }
        try {
            List<VideoShotDto> shots = videoCreationService.generateStoryboard(request);
            Map<String, Object> data = new HashMap<>();
            data.put("shots", shots);
            return AjaxResult.success("storyboard generated", data);
        } catch (Exception e) {
            return AjaxResult.error(e.getMessage());
        }
    }

    @PostMapping("/video/extract-tags")
    @Anonymous
    public AjaxResult extractVideoShotTags(@RequestBody VideoShotDto request) {
        if (request == null || request.getText() == null || request.getText().trim().isEmpty()) {
            return AjaxResult.error("shot text cannot be empty");
        }
        try {
            List<String> tags = videoCreationService.extractTags(request);
            Map<String, Object> data = new HashMap<>();
            data.put("tags", tags);
            return AjaxResult.success("tags extracted", data);
        } catch (Exception e) {
            return AjaxResult.error(e.getMessage());
        }
    }

    @PostMapping("/video/search-assets")
    public AjaxResult searchVideoAssets(@RequestBody VideoAssetSearchRequest request) {
        if (request == null || request.getShots() == null || request.getShots().isEmpty()) {
            return AjaxResult.error("shots cannot be empty");
        }
        try {
            List<VideoShotDto> shots = videoCreationService.searchAssets(request);
            Map<String, Object> data = new HashMap<>();
            data.put("shots", shots);
            return AjaxResult.success("assets matched", data);
        } catch (Exception e) {
            return AjaxResult.error(e.getMessage());
        }
    }

    @PostMapping("/video/compose")
    public AjaxResult composeVideo(@RequestBody VideoComposeRequest request) {
        if (request == null || request.getShots() == null || request.getShots().isEmpty()) {
            return AjaxResult.error("shots cannot be empty");
        }
        try {
            VideoComposeTaskDto task = videoCreationService.composeVideo(request);
            Map<String, Object> data = new HashMap<>();
            data.put("task", task);
            return AjaxResult.success("video compose task submitted", data);
        } catch (IllegalArgumentException e) {
            return AjaxResult.error(e.getMessage());
        }
    }

    @GetMapping("/video/task/{taskId}")
    public AjaxResult getVideoComposeTask(@PathVariable String taskId) {
        VideoComposeTaskDto task = videoCreationService.getComposeTask(taskId);
        if (task == null) {
            return AjaxResult.error("task not found");
        }
        Map<String, Object> data = new HashMap<>();
        data.put("task", task);
        return AjaxResult.success(data);
    }

    @GetMapping("/video/result/{id}")
    public AjaxResult getVideoCreationResult(@PathVariable Long id) {
        VideoCreationResult result = videoCreationService.getComposeResult(id);
        if (result == null) {
            return AjaxResult.error("result not found");
        }
        Map<String, Object> data = new HashMap<>();
        data.put("result", result);
        return AjaxResult.success(data);
    }
}
