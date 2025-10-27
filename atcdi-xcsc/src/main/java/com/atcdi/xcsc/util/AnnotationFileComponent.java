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

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.atcdi.common.constant.HttpStatus.SUCCESS;

@Component
public class AnnotationFileComponent {
    @Autowired
    private RestTemplate restTemplate;
    @Value(value = "${ai.url_annotation}")
    private String aiPostUrlAnnotation;
    @Value(value = "${ai.url_face}")
    private String aiPostUrlFace;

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
    public Map<Long, Map<String, String>> requestAiCommon(List<FilePathMapping> filePathMappingList) {
        Map<Long, Map<String, String>> resultMap = new HashMap<>();
        for (FilePathMapping mapping : filePathMappingList) {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            // 构建带查询参数的URL
            String urlWithParamsAnnotation = UriComponentsBuilder.fromHttpUrl(aiPostUrlAnnotation)
                    .queryParam("file_url", mapping.getMinioPath())
                    .toUriString();
            String urlWithParamsFace = UriComponentsBuilder.fromHttpUrl(aiPostUrlFace)
                    .queryParam("image_url", mapping.getMinioPath())
                    .toUriString();

            HttpEntity<String> entity = new HttpEntity<>(headers);
            Object resultAnnotation = null;
            Object resultFace = null;
            String annotationStr;
            String faceStr;
            try {
                // 调用自动标注接口
                ResponseEntity<AjaxResult> responseAnnotation = restTemplate.postForEntity(
                        urlWithParamsAnnotation, entity, AjaxResult.class);
                if (SUCCESS == responseAnnotation.getStatusCode().value() && responseAnnotation.getBody() != null) {
                    resultAnnotation = responseAnnotation.getBody().get("data");
                }
                // 调用人脸识别接口
                ResponseEntity<AjaxResult> responseFace = restTemplate.postForEntity(
                        urlWithParamsFace, entity, AjaxResult.class);
                List<String> faceList = null;
                if (SUCCESS == responseFace.getStatusCode().value() && responseFace.getBody() != null) {
                    AjaxResult ajaxResult = responseFace.getBody();
                    resultFace = ajaxResult.get("name_lst");
                    if (resultFace instanceof List<?>) {
                        faceList = (List<String>) resultFace;
                    } else {
                        // 类型不符时的处理（如日志记录）
                        faceList = Collections.emptyList();
                        System.err.println("name_lst 不是 List 类型，无法解析名字");
                    }
                }
                try {
                    // 用 ObjectMapper 将 Map 序列化为 JSON 字符串
                    annotationStr = new ObjectMapper().writeValueAsString(resultAnnotation);
                    faceStr = String.join(",", faceList );
                } catch (JsonProcessingException e) {
                    annotationStr = "{}"; // 序列化失败时的默认值
                    faceStr = "{}";
                }
                // 合并两个结果为Map
                Map<String, String> combinedResult = new HashMap<>();
                combinedResult.put("annotationAiResult", annotationStr);
                combinedResult.put("faceAiResult", faceStr);
                // 直接存入结果Map（不序列化）
                resultMap.put(mapping.getId(), combinedResult);

            } catch (Exception e) {
                // 异常处理：存入包含错误信息的Map
                Map<String, String> errorMap = new HashMap<>();
                String errorMsg = "调用AI接口失败：" + e.getMessage();
                errorMap.put("error", errorMsg);
                resultMap.put(mapping.getId(), errorMap);
                System.err.println("处理文件失败：" + mapping.getMinioPath() + "，错误：" + errorMsg);
            }
        }
        return resultMap;
    }
}
