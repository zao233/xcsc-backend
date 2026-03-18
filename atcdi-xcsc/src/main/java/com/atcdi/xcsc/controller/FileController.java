package com.atcdi.xcsc.controller;

import com.atcdi.common.core.controller.BaseController;
import com.atcdi.common.core.domain.AjaxResult;
import com.atcdi.xcsc.service.ISysFileService;
import io.minio.GetObjectArgs;
import io.minio.MinioClient;
import io.minio.StatObjectArgs;
import io.minio.StatObjectResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;


/**
 * 文件请求处理
 *
 * @author Alex
 */
@RestController
@RequestMapping("/minio")
public class FileController extends BaseController {

    private static final Logger log = LoggerFactory.getLogger(FileController.class);

    @Autowired
    private ISysFileService sysFileService;

    @Autowired
    private MinioClient minioClient;


    /**
     * 查询桶名称
     *
     * @param bucketName
     * @return
     */
    @GetMapping("/bucket")
    public AjaxResult bucket(String bucketName) {
        return toAjax(sysFileService.existBucket(bucketName));

    }


    /**
     * @param file 文件信息
     * @return
     */
    @PostMapping("/upload/head")
    public AjaxResult uploadHead(@RequestParam("file") MultipartFile file) {
        Object upload = sysFileService.uploadFile(file, "head/images/" + UUID.randomUUID());
        return success(upload);
    }

    /**
     * @param filePath 文件固定路径
     * @return
     */
    @GetMapping("/download")
    public ResponseEntity<byte[]> download(@RequestParam String filePath) throws Exception {
        ResponseEntity<byte[]> download = sysFileService.download(filePath);
        if (StringUtils.isEmpty(filePath)) {
            throw new Exception("文件路径为空！！！");
        }
        return download;

    }

    /**
     * 后端代理读取私有 MinIO 对象并以流方式写回前端（用于静态资源展示/预览）。
     *
     * 说明：
     * - 前端传 filePath（桶内 object key，非完整 http 地址）。
     * - 会透传 Range（视频拖拽等场景）。
     * - 支持前端把 bucketName 一起传入（便于兼容你原来的直连URL结构）。
     *
     * 示例：GET /minio/proxy?bucketName=xcsc&filePath=images/2026/03/a.jpg
     */
    @GetMapping("/proxy")
    public void proxy(@RequestParam("bucketName") String bucketName,
                      @RequestParam("filePath") String filePath,
                      HttpServletRequest request,
                      HttpServletResponse response) {
        if (StringUtils.isBlank(filePath)) {
            response.setStatus(HttpStatus.BAD_REQUEST.value());
            return;
        }

        if (StringUtils.isBlank(bucketName)) {
            response.setStatus(HttpStatus.BAD_REQUEST.value());
            return;
        }

        String decodedBucket = URLDecoder.decode(bucketName, StandardCharsets.UTF_8);
        String objectKey = URLDecoder.decode(filePath, StandardCharsets.UTF_8);
//        String decodedBucket = bucketName;
//        String objectKey = filePath;
        String range = request.getHeader(HttpHeaders.RANGE);

        try {
            StatObjectResponse stat = minioClient.statObject(
                    StatObjectArgs.builder().bucket(decodedBucket).object(objectKey).build()
            );

            String contentType = stat.contentType();
            if (StringUtils.isBlank(contentType)) {
                contentType = MediaType.APPLICATION_OCTET_STREAM_VALUE;
            }
            response.setHeader(HttpHeaders.CONTENT_TYPE, contentType);
            response.setHeader(HttpHeaders.CACHE_CONTROL, "private, max-age=300");
            response.setHeader(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS,
                    "Content-Range, Accept-Ranges, Content-Length, Content-Type");
            response.setHeader(HttpHeaders.ACCEPT_RANGES, "bytes");

            GetObjectArgs.Builder getBuilder = GetObjectArgs.builder()
                    .bucket(decodedBucket)
                    .object(objectKey);

            if (StringUtils.isNotBlank(range) && range.startsWith("bytes=")) {
                long size = stat.size();
                long start;
                long end;

                String spec = range.substring("bytes=".length()).trim();
                String[] parts = spec.split("-", 2);
                String startStr = parts.length > 0 ? parts[0].trim() : "";
                String endStr = parts.length > 1 ? parts[1].trim() : "";

                if (StringUtils.isBlank(startStr)) {
                    long suffixLen = Long.parseLong(endStr);
                    start = Math.max(0, size - suffixLen);
                    end = size - 1;
                } else {
                    start = Long.parseLong(startStr);
                    end = StringUtils.isBlank(endStr) ? (size - 1) : Long.parseLong(endStr);
                    if (end >= size) {
                        end = size - 1;
                    }
                }

                if (start < 0 || start >= size || end < start) {
                    response.setStatus(HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE.value());
                    response.setHeader(HttpHeaders.CONTENT_RANGE, "bytes */" + size);
                    return;
                }

                long length = end - start + 1;
                getBuilder.offset(start).length(length);

                response.setStatus(HttpStatus.PARTIAL_CONTENT.value());
                response.setHeader(HttpHeaders.CONTENT_RANGE, "bytes " + start + "-" + end + "/" + size);
                response.setHeader(HttpHeaders.CONTENT_LENGTH, String.valueOf(length));
            } else {
                response.setStatus(HttpStatus.OK.value());
                response.setHeader(HttpHeaders.CONTENT_LENGTH, String.valueOf(stat.size()));
            }

            try (InputStream in = minioClient.getObject(getBuilder.build())) {
                in.transferTo(response.getOutputStream());
                response.flushBuffer();
            }
        } catch (Exception e) {
            log.error("MinIO proxy失败, bucket={}, objectKey={}, err={}", decodedBucket, objectKey, e.getMessage(), e);
            response.setStatus(HttpStatus.NOT_FOUND.value());
        }
    }

    /**
     * 获取带时效签名的临时预览URL。
     * @param filePath 桶内对象Key（不是完整http地址）
     */
    @GetMapping("/getPreviewUrl")
    public AjaxResult getPreviewUrl(@RequestParam String filePath) {
        String previewUrl = sysFileService.getPreviewUrl(filePath);
        return success(previewUrl);
    }

    /**
     * 根据桶名称和文件完整路径删除文件
     *
     * @param filePath
     * @return
     */
    @DeleteMapping("/removeObjects")
    public AjaxResult removeObjects(@RequestBody List<String> filePath) {
        Boolean results = sysFileService.removeObjects(filePath);
        return toAjax(results);
    }

}
