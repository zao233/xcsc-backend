package com.atcdi.xcsc.util;

import com.atcdi.common.core.domain.AjaxResult;
import com.atcdi.xcsc.domain.FilePathMapping;
import com.atcdi.xcsc.domain.SearchHistory;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.DefaultUriBuilderFactory;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.*;
import java.util.stream.Collectors;

import static com.atcdi.common.constant.HttpStatus.SUCCESS;

@Component
public class AnnotationFileComponent {
    private static final Logger log = LoggerFactory.getLogger(AnnotationFileComponent.class);
    @Autowired
    private RestTemplate restTemplate;

    @Value(value = "${ai.url_annotation}")
    private String aiPostUrlAnnotation;
    @Value(value = "${ai.url_face}")
    private String aiPostUrlFace;
    @Value(value = "${ai.url_search}")
    private String aiPostUrlSearch;
    @Value(value = "${ai.url_analysis_filename}")
    private String aiPostUrlFilename;
    /**
     * 工具方法：获取文件后缀（包含"."，如".jpg"）
     * @param filePath 文件路径或URL
     * @return 文件后缀（如".mp4"、".png"），无后缀返回空字符串
     */
    private String getFileSuffix(String filePath) {
        if (filePath == null || filePath.isEmpty()) {
            return "";
        }
        int lastDotIndex = filePath.lastIndexOf(".");
        // 确保"."不是最后一个字符，且后面有内容（避免".xxx/"这种路径后缀）
        if (lastDotIndex != -1 && lastDotIndex < filePath.length() - 1) {
            return filePath.substring(lastDotIndex);
        }
        return "";
    }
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
        Set<String> SUPPORTED_IMAGE_SUFFIXES = new HashSet<>(Arrays.asList(
                "jpg", "jpeg", "png", "bmp", "gif"
        ));
        Set<String> SUPPORTED_DOCUMENT_SUFFIXES = new HashSet<>(Arrays.asList(
                "docx", "pptx", "pdf"
        ));
        for (FilePathMapping mapping : filePathMappingList) {
            // 设置 URI 编码策略
            DefaultUriBuilderFactory uriBuilderFactory = new DefaultUriBuilderFactory();
            uriBuilderFactory.setEncodingMode(DefaultUriBuilderFactory.EncodingMode.VALUES_ONLY);
            restTemplate.setUriTemplateHandler(uriBuilderFactory);

            // todo  文档类型在上一级做自己的处理逻辑 解耦
            if(SUPPORTED_DOCUMENT_SUFFIXES.contains(mapping.getFileType().toLowerCase())){
                continue;
            }
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            // 构建带查询参数的URL
            String urlWithParamsAnnotation = UriComponentsBuilder.fromHttpUrl(aiPostUrlAnnotation)
                    .queryParam("file_url", mapping.getMinioPath())
                    .toUriString();

            String urlWithParamsFilename = UriComponentsBuilder.fromHttpUrl(aiPostUrlFilename)
                    .queryParam("file_name", mapping.getFileName())
                    .toUriString();

            HttpEntity<String> entity = new HttpEntity<>(headers);
            Object resultAnnotation = null;
            Object resultRelatedThemes = null;
            Object resultFace = null;
            Object resultFilename = null;
            String annotationStr;
            String faceStr;
            String filenameStr;
            try {
                // 调用自动标注接口
                ResponseEntity<AjaxResult> responseAnnotation = restTemplate.postForEntity(
                        urlWithParamsAnnotation, entity, AjaxResult.class);
                if (SUCCESS == responseAnnotation.getStatusCode().value() && responseAnnotation.getBody() != null) {
                    resultAnnotation = responseAnnotation.getBody().get("data");
                    resultRelatedThemes = responseAnnotation.getBody().get("relatedThemes");
                }

                // 调用文件名解析接口
                ResponseEntity<AjaxResult> responseFilename = restTemplate.getForEntity(
                        urlWithParamsFilename, AjaxResult.class);
                if (SUCCESS == responseFilename.getStatusCode().value() && responseFilename.getBody() != null) {
                    resultFilename = responseFilename.getBody().get("data");
                }

                Map<String, Object> fileMap = (Map<String, Object>) resultFilename;
                String locationInfoStr = (String) fileMap.get("locationInfo");
                String personNamesStr = (String) fileMap.get("personNames");
                String eventInfoStr = (String) fileMap.get("eventInfo");
                String relatedThemesStr = (String)resultRelatedThemes;
                        List<String> faceList = new ArrayList<>();
                if (SUPPORTED_IMAGE_SUFFIXES.contains(mapping.getFileType())) {
                    // 调用人脸识别接口
                    String urlWithParamsFace = UriComponentsBuilder.fromHttpUrl(aiPostUrlFace)
                            .queryParam("image_url", mapping.getMinioPath())
                            .toUriString();
                    ResponseEntity<AjaxResult> responseFace = restTemplate.postForEntity(
                            urlWithParamsFace, entity, AjaxResult.class);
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
                        System.out.println(faceList);
                    }
                }
                else {
                    // 非图片：记录日志，人脸结果返回空字符串
                    faceList = Collections.emptyList();
                    System.out.println("文件：" +mapping.getMinioPath() + "，后缀" + mapping.getFileType() + "不是支持的图片格式，跳过人脸识别接口");
                }
                try {
                    // 用 ObjectMapper 将 Map 序列化为 JSON 字符串
                    annotationStr = new ObjectMapper().writeValueAsString(resultAnnotation);
                    faceStr = String.join(",", faceList );
                    filenameStr = new ObjectMapper().writeValueAsString(resultFilename);
                } catch (JsonProcessingException e) {
                    annotationStr = "{}"; // 序列化失败时的默认值
                    faceStr = "{}";
                    filenameStr = "{}";
                }
                // 合并两个结果为Map
                Map<String, String> combinedResult = new HashMap<>();
                combinedResult.put("annotationAiResult", annotationStr);
                combinedResult.put("faceAiResult", faceStr);
                combinedResult.put("locationInfo", locationInfoStr);
                combinedResult.put("personNames", personNamesStr);
                combinedResult.put("eventInfo", eventInfoStr);
                combinedResult.put("relatedThemes", relatedThemesStr);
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

    /**
     * Ai搜索调用
     */
    public String requestAiSearch(SearchHistory searchHistory) {

        // 设置 URI 编码策略
        DefaultUriBuilderFactory uriBuilderFactory = new DefaultUriBuilderFactory();
        uriBuilderFactory.setEncodingMode(DefaultUriBuilderFactory.EncodingMode.VALUES_ONLY);
        restTemplate.setUriTemplateHandler(uriBuilderFactory);

        log.info("后端接收的搜索词：{}", searchHistory.getQuery());

        // 构建带 query 的 URL
        String urlWithParamsSearch = UriComponentsBuilder.fromHttpUrl(aiPostUrlSearch)
                .queryParam("query", searchHistory.getQuery())
                .toUriString();

        // 通过 GET 请求调用 milvus_search
        ResponseEntity<AjaxResult> responseSearch =
                restTemplate.getForEntity(urlWithParamsSearch, AjaxResult.class);

        Object resultSearch = null;

        if (responseSearch.getStatusCode().is2xxSuccessful() && responseSearch.getBody() != null) {
            resultSearch = responseSearch.getBody().get("data");
        }

        if (resultSearch == null) {
            log.warn("milvus_search 返回数据为空，query={}", searchHistory.getQuery());
            return "";
        }

        List<Integer> searchList = (List<Integer>) resultSearch;

        // 拼接id字符串，转成 "1,2,3" 字符串
        List<String> idStrList = searchList.stream()
                .map(String::valueOf)
                .collect(Collectors.toList());

        String searchStr = String.join(",", idStrList);
        log.info("milvus_search 查询结果：{}", searchStr);

        return searchStr;
    }

}