package com.atcdi.xcsc.util;

import com.atcdi.common.core.domain.AjaxResult;
import com.atcdi.xcsc.domain.FilePathMapping;
import com.atcdi.xcsc.domain.SearchHistory;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.http.Method;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.DefaultUriBuilderFactory;
import org.springframework.web.util.UriComponentsBuilder;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.util.*;
import java.util.stream.Collectors;

import static com.atcdi.common.constant.HttpStatus.SUCCESS;

@Component
public class AnnotationFileComponent {
    private static final Logger log = LoggerFactory.getLogger(AnnotationFileComponent.class);
    @Autowired
    private RestTemplate restTemplate;
    @Autowired
    private MinioConfig minioConfig;
    @Autowired
    private io.minio.MinioClient minioClient;

    @Value(value = "${ai.url_annotation}")
    private String aiPostUrlAnnotation;
    @Value(value = "${ai.url_face}")
    private String aiPostUrlFace;
    @Value(value = "${ai.url_search}")
    private String aiPostUrlSearch;
    @Value(value = "${ai.url_analysis_filename}")
    private String aiPostUrlFilename;

    private final ObjectMapper objectMapper = new ObjectMapper();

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
     * 根据 mapping.getMinioPath() 提取桶名和对象路径，生成带签名的临时访问 URL
     *
     * @param minioPath 文件路径
     * @return 带签名的临时访问 URL
     * @throws Exception 生成签名 URL 时可能发生的异常
     */
    public String getSignedUrlFromMinioPath(String minioPath){
//        if (mapping == null || mapping.getMinioPath() == null || mapping.getMinioPath().isEmpty()) {
//            return null;
//        }
//
//        String minioPath = mapping.getMinioPath();
        
        // 从完整的 MinIO URL 中提取 bucket 和 object key
        // 格式示例：http://172.16.133.149:9000/bucketName/objectKey

        String minioUrl = minioConfig.getUrl();
        // 截取主机后的部分
        String pathAfterHost = minioPath.substring(minioUrl.length());
        // 清理所有无效前置字符 + 标准化斜杠
        pathAfterHost = pathAfterHost.replaceAll("^[^/]*", "").replaceAll("/+", "/").replaceAll("^/", "");

        int idx = pathAfterHost.indexOf('/');
        String bucketName = pathAfterHost.substring(0, idx);
        String objectKey = pathAfterHost.substring(idx + 1);
        String signedUrl = "";
        // 使用 MinIO SDK 生成带签名的临时访问 URL
        try {
            signedUrl = minioClient.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                    .method(Method.GET)
                    .bucket(bucketName)
                    .object(objectKey)
                    .build());
            log.info("文件预览链接{}",signedUrl);
        } catch (Exception e) {
            log.error("获取文件预览外链失败{}", e.getMessage());
            return signedUrl;
        }
        return signedUrl;
//        String encodedPath;
//        try {
//            encodedPath = URLDecoder.decode(signedUrl, "UTF-8");
//        } catch (UnsupportedEncodingException e) {
//            throw new RuntimeException(e);
//        }
//        return encodedPath;

    }

    /**
     * 定时任务调用批注接口
     */
    public void batchAnnotation() {

    }

    /**
     * 单条调用 ai 接口（标注 + 文件名解析 + 可选人脸）
     *
     * <p>返回结构：
     * <ul>
     *   <li>annotationAiResult：标注结果（JSON字符串）</li>
     *   <li>faceAiResult：人脸识别结果（逗号拼接字符串）</li>
     *   <li>locationInfo / personNames / eventInfo：文件名解析结果</li>
     *   <li>relatedThemes：相关主题</li>
     *   <li>error：发生异常时的错误信息</li>
     * </ul>
     */
    public Map<String, String> requestAiCommon(FilePathMapping mapping) {
        Map<String, String> combinedResult = new HashMap<>();
        if (mapping == null) {
            combinedResult.put("error", "mapping is null");
            return combinedResult;
        }

        // 支持的图片格式
        Set<String> SUPPORTED_IMAGE_SUFFIXES = new HashSet<>(Arrays.asList(
                "jpg", "jpeg", "png", "bmp", "gif"
        ));
        // 新增：支持的视频格式（所有常见视频）
        Set<String> SUPPORTED_VIDEO_SUFFIXES = new HashSet<>(Arrays.asList(
                "mp4", "avi", "mov", "flv", "mkv", "wmv", "webm", "mpeg", "mpg", "m4v"
        ));
        // 支持的文档格式
        Set<String> SUPPORTED_DOCUMENT_SUFFIXES = new HashSet<>(Arrays.asList(
                "docx", "pptx", "pdf"
        ));

        // 设置 URI 编码策略
        DefaultUriBuilderFactory uriBuilderFactory = new DefaultUriBuilderFactory();
        uriBuilderFactory.setEncodingMode(DefaultUriBuilderFactory.EncodingMode.VALUES_ONLY);
        restTemplate.setUriTemplateHandler(uriBuilderFactory);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        // 构建带查询参数的URL
        String urlWithParamsAnnotation = UriComponentsBuilder.fromHttpUrl(aiPostUrlAnnotation)
                .queryParam("file_url", getSignedUrlFromMinioPath(mapping.getMinioPath()))
                .toUriString();

        String safeFileName = mapping.getFileName().replace("\"", "").replace("“", "").replace("”", "");
        String urlWithParamsFilename = UriComponentsBuilder.fromHttpUrl(aiPostUrlFilename)
                .queryParam("file_name", safeFileName)
                .toUriString();

        HttpEntity<String> entity = new HttpEntity<>(headers);
        Object resultAnnotation = null;
        Object resultRelatedThemes = null;
        Object resultFace = null;
        Object resultFilename = null;
        String annotationStr;
        String faceStr;
        String filenameStr;
        Object data = null;

        try {
            // 调用自动标注接口
            ResponseEntity<AjaxResult> responseAnnotation = restTemplate.postForEntity(
                    urlWithParamsAnnotation, entity, AjaxResult.class);
            if (SUCCESS == responseAnnotation.getStatusCode().value() && responseAnnotation.getBody() != null) {
                resultAnnotation = responseAnnotation.getBody().get("data");
                resultRelatedThemes = responseAnnotation.getBody().get("relatedThemes");
            }

            // 调用文件名解析接口
            String rawResponse = restTemplate.getForObject(urlWithParamsFilename, String.class);
            if (rawResponse != null && rawResponse.contains("data")) {
                Map<String, Object> resultMap = objectMapper.readValue(
                        rawResponse,
                        new TypeReference<Map<String, Object>>() {}
                );
                data = resultMap.get("data");
            }
//            ResponseEntity<AjaxResult> responseFilename = restTemplate.getForEntity(
//                    urlWithParamsFilename, AjaxResult.class);
//            if (SUCCESS == responseFilename.getStatusCode().value() && responseFilename.getBody() != null) {
//                resultFilename = responseFilename.getBody().get("data");
//            }

            String locationInfoStr = "";
            String personNamesStr = "";
            String eventInfoStr = "";
            if (data instanceof Map) {
                Map<String, Object> fileMap = (Map<String, Object>) data;
                locationInfoStr = (String) fileMap.getOrDefault("locationInfo", "");
                personNamesStr = (String) fileMap.getOrDefault("personNames", "");
                eventInfoStr = (String) fileMap.getOrDefault("eventInfo", "");
            }
            String relatedThemesStr = (String) resultRelatedThemes;

            List<String> faceList = new ArrayList<>();
            String fileTypeLower = mapping.getFileType() == null ? "" : mapping.getFileType().toLowerCase();
            // 图片 OR 视频 → 都调用人脸识别接口
            boolean isImageOrVideo = SUPPORTED_IMAGE_SUFFIXES.contains(fileTypeLower)
                    || SUPPORTED_VIDEO_SUFFIXES.contains(fileTypeLower);
            if (isImageOrVideo) {
                // 调用人脸识别接口（图片 + 视频都走这里）
                String urlWithParamsFace = UriComponentsBuilder.fromHttpUrl(aiPostUrlFace)
                        .queryParam("image_url", getSignedUrlFromMinioPath(mapping.getMinioPath()))
                        .toUriString();
                ResponseEntity<AjaxResult> responseFace = restTemplate.postForEntity(
                        urlWithParamsFace, entity, AjaxResult.class);
                if (SUCCESS == responseFace.getStatusCode().value() && responseFace.getBody() != null) {
                    AjaxResult ajaxResult = responseFace.getBody();
                    resultFace = ajaxResult.get("name_lst");
                    if (resultFace instanceof List<?>) {
                        faceList = (List<String>) resultFace;
                    } else {
                        faceList = Collections.emptyList();
                        System.err.println("name_lst 不是 List 类型，无法解析名字");
                    }
                    System.out.println("人脸识别结果：" + faceList);
                }
            } else {
                // 非图片/视频：跳过人脸识别
                faceList = Collections.emptyList();
                System.out.println("文件：" + getSignedUrlFromMinioPath(mapping.getMinioPath()) + "，后缀" + mapping.getFileType() + "不是图片/视频，跳过人脸识别接口");
            }

            try {
                annotationStr = new ObjectMapper().writeValueAsString(resultAnnotation);
                faceStr = String.join(",", faceList);
                filenameStr = new ObjectMapper().writeValueAsString(resultFilename);
            } catch (JsonProcessingException e) {
                annotationStr = "{}"; // 序列化失败时的默认值
                faceStr = "{}";
                filenameStr = "{}";
            }

            combinedResult.put("annotationAiResult", annotationStr);
            combinedResult.put("faceAiResult", faceStr);
            combinedResult.put("locationInfo", locationInfoStr);
            combinedResult.put("personNames", personNamesStr);
            combinedResult.put("eventInfo", eventInfoStr);
            combinedResult.put("relatedThemes", relatedThemesStr);

        } catch (Exception e) {
            String errorMsg = "调用AI接口失败：" + e.getMessage();
            combinedResult.put("error", errorMsg);
            System.err.println("处理文件失败：" + getSignedUrlFromMinioPath(mapping.getMinioPath()) + "，错误：" + errorMsg);
        }

        return combinedResult;
    }

    /**
     * 批量调用ai接口并且维护状态（兼容保留：内部逐条调用 {@link #requestAiCommon(FilePathMapping)}）
     *
     * @param filePathMappingList 文件列表
     * @return id -> 标注结果
     */
    public Map<Long, Map<String, String>> requestAiCommon(List<FilePathMapping> filePathMappingList) {
        Map<Long, Map<String, String>> resultMap = new HashMap<>();
        if (filePathMappingList == null) {
            return resultMap;
        }
        for (FilePathMapping mapping : filePathMappingList) {
            if (mapping == null) {
                continue;
            }
            // getId() 很可能是 long 基本类型，不能与 null 比较
            resultMap.put(mapping.getId(), requestAiCommon(mapping));
        }
        return resultMap;
    }

    public List<Long> requestAiSearchIds(String query, Integer topK) {
        if (query == null || query.trim().isEmpty()) {
            return Collections.emptyList();
        }

        DefaultUriBuilderFactory uriBuilderFactory = new DefaultUriBuilderFactory();
        uriBuilderFactory.setEncodingMode(DefaultUriBuilderFactory.EncodingMode.VALUES_ONLY);
        restTemplate.setUriTemplateHandler(uriBuilderFactory);

        log.info("后端接收的搜索词：{}", query);

        String urlWithParamsSearch = UriComponentsBuilder.fromHttpUrl(aiPostUrlSearch)
                .queryParam("query", query)
                .toUriString();

        ResponseEntity<AjaxResult> responseSearch =
                restTemplate.getForEntity(urlWithParamsSearch, AjaxResult.class);

        Object resultSearch = null;
        if (responseSearch.getStatusCode().is2xxSuccessful() && responseSearch.getBody() != null) {
            resultSearch = responseSearch.getBody().get("data");
        }

        if (!(resultSearch instanceof List<?>)) {
            log.warn("milvus_search 返回数据为空或类型异常，query={}, data={}", query, resultSearch);
            return Collections.emptyList();
        }

        List<Long> searchList = ((List<?>) resultSearch).stream()
                .map(this::toLongId)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());

        if (topK != null && topK > 0 && searchList.size() > topK) {
            return searchList.subList(0, topK);
        }
        return searchList;
    }

    private Long toLongId(Object id) {
        if (id instanceof Number) {
            return ((Number) id).longValue();
        }
        if (id instanceof String) {
            try {
                return Long.parseLong(((String) id).trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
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

        return String.join(",", idStrList);
    }
}
