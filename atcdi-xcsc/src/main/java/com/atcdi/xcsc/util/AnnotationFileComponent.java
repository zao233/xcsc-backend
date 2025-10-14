package com.atcdi.xcsc.util;

import com.atcdi.common.core.domain.AjaxResult;
import com.atcdi.xcsc.domain.FilePathMapping;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.atcdi.common.constant.HttpStatus.SUCCESS;

@Component
public class AnnotationFileComponent {
    @Autowired
    private RestTemplate restTemplate;
    @Value(value = "${ai.url}")
    private String aiPostUrl;

    /**
     * 定时任务调用批注接口
     */
    public void batchAnnotation() {

    }

    /**
     * 批量调用ai接口并且维护状态
     *
     * @param filePathMappingList
     * @return
     */
    public Map<Long, String> requestAiCommon(List<FilePathMapping> filePathMappingList) {
        Map<Long, String> map = new HashMap<>();
        for (FilePathMapping mapping : filePathMappingList) {
            RestTemplate restTemplate = new RestTemplate();
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            // 使用 UriComponentsBuilder 构建带查询参数的URL
            String urlWithParams = UriComponentsBuilder.fromHttpUrl(aiPostUrl).queryParam("file_url", mapping.getMinioPath()).toUriString();

            HttpEntity<String> entity = new HttpEntity<>(headers);

            try {
                ResponseEntity<AjaxResult> response = restTemplate.postForEntity(urlWithParams, entity, AjaxResult.class);
                // 替换第64行附近的代码为以下内容：
                if (SUCCESS == response.getStatusCode().value()) {
                    // 假设 AjaxResult 中的 data 字段即为所需数据
                    AjaxResult ajaxResult = response.getBody();
                    Object object = ajaxResult.get("data");
                    ObjectMapper objectMapper = new ObjectMapper();
                    try {
                        String jsonString = objectMapper.writeValueAsString(object);
                        map.put(mapping.getId(), jsonString);
                    } catch (JsonProcessingException e) {
                        map.put(mapping.getId(), "{}");
                    }

                }
            } catch (Exception e) {
                System.err.println("Error calling AI service for file: " + mapping.getMinioPath() + ", error: " + e.getMessage());
            }
        }

        return map;

    }
}
