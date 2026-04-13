package com.atcdi.xcsc.controller;

import cn.hutool.http.HttpUtil;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;


@RestController
public class AICreationController {

    @Value("${ai.image.doubao-seedream-4-5-251128}")
    private String imageApiUrl;

    @GetMapping("/api/generate-image")
    public Map<String, Object> generate(
            @RequestParam String prompt,
            @RequestParam String size
    ) {
        Map<String, Object> result = new HashMap<>();
        try {
            // 构造参数
            Map<String, Object> params = new HashMap<>();
            params.put("prompt", prompt);
            params.put("size", size);

            // 转发到 Python API
            String response = HttpUtil.get(imageApiUrl, params);
            result = cn.hutool.json.JSONUtil.toBean(response, Map.class);
            System.out.println("中转结果：" + response);

        } catch (Exception e) {
            result.put("code", -1);
            result.put("msg", "中转失败：" + e.getMessage());
        }
        return result;
    }
}