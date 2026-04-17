package com.atcdi.xcsc.service.impl;

import cn.hutool.core.util.StrUtil;
import com.atcdi.xcsc.domain.FilePathMapping;
import com.atcdi.xcsc.domain.FileProcessMessage;
import com.atcdi.xcsc.domain.FileProcessResult;
import com.atcdi.xcsc.domain.ObjectItem;
import com.atcdi.xcsc.service.IFilePathMappingService;
import com.atcdi.xcsc.service.ISysFileService;
import com.atcdi.xcsc.util.MinioConfig;
import com.twelvemonkeys.imageio.plugins.jpeg.JPEGImageReaderSpi;
import io.minio.*;
import io.minio.http.Method;
import io.minio.messages.DeleteError;
import io.minio.messages.DeleteObject;
import io.minio.messages.Item;
import net.coobird.thumbnailator.Thumbnails;
import org.apache.commons.compress.utils.IOUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.poi.ss.usermodel.Workbook;
import org.bytedeco.ffmpeg.global.avcodec;
import org.bytedeco.ffmpeg.global.avutil;
import org.bytedeco.javacv.FFmpegFrameGrabber;
import org.bytedeco.javacv.FFmpegFrameRecorder;
import org.bytedeco.javacv.Frame;
import org.bytedeco.javacv.Java2DFrameConverter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.FileCopyUtils;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.spi.IIORegistry;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

/**
 * Minio 文件存储
 *
 * @author Alex
 */
@Primary
@Service
public class MinioSysFileServiceImpl implements ISysFileService {
    private static final Logger log = LoggerFactory.getLogger(MinioSysFileServiceImpl.class);
    @Autowired
    private MinioConfig minioConfig;
    @Autowired
    private MinioClient minioClient;
    @Autowired
    private AsyncMediaProcessService asyncMediaProcessService;
    @Autowired
    private IFilePathMappingService filePathMappingService;
    // 临时文件目录
    private String tempDir =System.getProperty("user.dir") + File.separator + "minio_upload_temp";;

    // 支持的视频格式（统一复用 MimeTypeUtils，避免散落白名单常量）
    private static final List<String> SUPPORTED_VIDEO_SUFFIX = Arrays.asList(
            com.atcdi.common.utils.file.MimeTypeUtils.VIDEO_EXTENSION
    );
    // 支持的图片后缀（统一复用 MimeTypeUtils，避免散落白名单常量）
    private static final List<String> SUPPORTED_IMAGE_SUFFIX = Arrays.asList(
            com.atcdi.common.utils.file.MimeTypeUtils.IMAGE_EXTENSION
    );
    // 自定义临时目录（避免Tomcat临时文件清理问题）
    private static final String CUSTOM_TEMP_DIR = System.getProperty("user.dir") + File.separator + "minio_upload_temp";
    // MinIO 要求的最小分块大小：5MiB（5*1024*1024 = 5242880 字节）
    private static final long MINIO_MIN_PART_SIZE = 5 * 1024 * 1024L;
    // 封面桶名称
    @Value("${minio.CoverBucketName}")
    private String coverBucketName;
    // 封面格式
    private static final String COVER_FORMAT = "jpg";
    private static final String COVER_CONTENT_TYPE = "image/jpeg";

    // 缩略图尺寸配置（可抽离到配置文件）
    private static final int THUMBNAIL_WIDTH = 320;  // 列表页缩略图宽度
    private static final int THUMBNAIL_HEIGHT = 180; // 列表页缩略图高度
    private static final float THUMBNAIL_QUALITY = 0.8f; // 缩略图压缩质量（0.0-1.0）




    /**
     * 比较MultipartFile与MinIO上的文件是否为同一个文件
     *
     * @param multipartFile 本地文件
     * @param objectName    对象名称(文件路径)
     * @return 如果文件相同返回true，否则返回false
     * @throws IOException              IO异常
     * @throws NoSuchAlgorithmException 哈希算法异常
     */
    public boolean isSameFile(MultipartFile multipartFile,
                              String objectName)
            throws IOException, NoSuchAlgorithmException {
        // 首先比较文件大小，如果大小不同，直接返回false
        String bucketName = minioConfig.getBucketName();

        // 计算本地文件的MD5哈希
        String localFileHash = calculateFileHash(multipartFile.getInputStream(), "MD5");

        // 计算MinIO文件的MD5哈希
        String minioFileHash = calculateMinioFileHash(minioClient, bucketName, objectName, "MD5");

        // 比较哈希值
        return localFileHash.equalsIgnoreCase(minioFileHash);
    }

    /**
     * 计算输入流的哈希值
     *
     * @param inputStream 输入流
     * @param algorithm   哈希算法(如MD5, SHA-256)
     * @return 哈希值的十六进制字符串
     * @throws IOException              IO异常
     * @throws NoSuchAlgorithmException 哈希算法异常
     */
    private String calculateFileHash(InputStream inputStream, String algorithm)
            throws IOException, NoSuchAlgorithmException {
        MessageDigest digest = MessageDigest.getInstance(algorithm);
        byte[] buffer = new byte[8192];
        int bytesRead;

        while ((bytesRead = inputStream.read(buffer)) != -1) {
            digest.update(buffer, 0, bytesRead);
        }

        // 关闭输入流
        inputStream.close();

        // 将哈希值转换为十六进制字符串
        StringBuilder hexString = new StringBuilder();
        for (byte b : digest.digest()) {
            String hex = Integer.toHexString(0xff & b);
            if (hex.length() == 1) {
                hexString.append('0');
            }
            hexString.append(hex);
        }

        return hexString.toString();
    }

    /**
     * 计算MinIO上文件的哈希值
     *
     * @param minioClient MinIO客户端
     * @param bucketName  存储桶名称
     * @param objectName  对象名称
     * @param algorithm   哈希算法
     * @return 哈希值的十六进制字符串
     * @throws IOException              IO异常
     * @throws NoSuchAlgorithmException 哈希算法异常
     */
    private String calculateMinioFileHash(MinioClient minioClient, String bucketName,
                                          String objectName, String algorithm)
            throws IOException {
        try (InputStream stream = minioClient.getObject(
                GetObjectArgs.builder()
                        .bucket(bucketName)
                        .object(objectName)
                        .build()
        )) {
            return calculateFileHash(stream, algorithm);
        } catch (Exception e) {
            throw new IOException("获取MinIO文件失败: " + e.getMessage(), e);
        }
    }

    /**
     * description: 判断bucket是否存在，不存在则创建
     *
     * @return: void
     */
    public Boolean existBucket(String name) {
        try {
            boolean exists = minioClient.bucketExists(BucketExistsArgs.builder().bucket(name).build());
            if (!exists) {
                minioClient.makeBucket(MakeBucketArgs.builder().bucket(name).build());
            }
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    /**
     * 创建存储bucket
     *
     * @param bucketName 存储bucket名称
     * @return Boolean
     */
    public Boolean makeBucket(String bucketName) {
        try {
            minioClient.makeBucket(MakeBucketArgs.builder()
                    .bucket(bucketName)
                    .build());
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
        return true;
    }

    /**
     * 删除存储bucket
     *
     * @param bucketName 存储bucket名称
     * @return Boolean
     */
    public Boolean removeBucket(String bucketName) {
        try {
            minioClient.removeBucket(RemoveBucketArgs.builder()
                    .bucket(bucketName)
                    .build());
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
        return true;
    }

    /**
     * 利用文件流上传到指定路径生成excel
     *
     * @param workbook
     * @param bucketName
     * @param filePath
     * @return
     */

    private String uploadFileByStream(Workbook workbook, String bucketName, String filePath) {
        // 将Workbook对象转换为字节数组
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        try {
            workbook.write(outputStream);
            byte[] data = outputStream.toByteArray();
            PutObjectArgs putObjectArgs = PutObjectArgs.builder()
                    .bucket(bucketName)
                    .object(filePath)
                    .stream(new ByteArrayInputStream(data), data.length, -1)
                    .build();
            minioClient.putObject(putObjectArgs);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        String previewUrl = getUrlCommon(filePath, bucketName);
        return previewUrl;

    }


    /**
     * 判断对象是否存在（存在返回true；不存在返回false；其他异常继续抛出）
     */
    private boolean objectExists(String bucketName, String objectName) {
        try {
            minioClient.statObject(StatObjectArgs.builder()
                    .bucket(bucketName)
                    .object(objectName)
                    .build());
            return true;
        } catch (io.minio.errors.ErrorResponseException e) {
            // NoSuchKey / NoSuchObject 表示对象不存在
            if (e.errorResponse() != null && "NoSuchKey".equalsIgnoreCase(e.errorResponse().code())) {
                return false;
            }
            throw new RuntimeException("检查MinIO对象是否存在失败：" + e.getMessage(), e);
        } catch (Exception e) {
            throw new RuntimeException("检查MinIO对象是否存在失败：" + e.getMessage(), e);
        }
    }

    /**
     * 将唯一标识追加到文件名后（保留原扩展名），仅用于MinIO对象名区分。
     * 例：a.pdf + 123 => a_123.pdf
     */
    private String appendUniqueIdToFilename(String originalFilename, String uniqueId) {
        if (StringUtils.isBlank(originalFilename)) {
            return uniqueId;
        }
        String decoded = URLDecoder.decode(originalFilename, StandardCharsets.UTF_8);
        int lastDotIndex = decoded.lastIndexOf('.');
        if (lastDotIndex > 0 && lastDotIndex < decoded.length() - 1) {
            String prefix = decoded.substring(0, lastDotIndex);
            String suffix = decoded.substring(lastDotIndex); // 含.
            return prefix + "_" + uniqueId + suffix;
        }
        return decoded + "_" + uniqueId;
    }
    /**
     * 上传minio的公共方法
     *
     * @param file       文件
     * @param filePath   文件路径
     * @param bucketName 桶名
     * @return
     */
    private String uploadCommon(MultipartFile file, String filePath, String bucketName) {
        if (Objects.isNull(file)) {
            return StrUtil.EMPTY;
        }
        String fileName;
        fileName = URLDecoder.decode(file.getOriginalFilename(), StandardCharsets.UTF_8);
        // 给对象名追加时间戳，避免同名覆盖；前端展示仍使用原文件名
        fileName = appendUniqueIdToFilename(fileName, String.valueOf(System.currentTimeMillis()));
        fileName = StrUtil.format("{}/{}", filePath, fileName);

        // 同一目录下文件名唯一：存在则拒绝上传，禁止覆盖
        if (objectExists(bucketName, fileName)) {
            throw new RuntimeException("同一目录下已存在同名文件，禁止覆盖：" + fileName);
        }

        InputStream in = null;
        try {
            in = file.getInputStream();
            minioClient.putObject(PutObjectArgs.builder()
                    .bucket(bucketName)
                    .object(fileName)
                    .stream(in, in.available(), -1)
                    .contentType(file.getContentType())
                    .build()
            );
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            IOUtils.closeQuietly(in);
        }
        String previewUrl = getUrlCommon(fileName, bucketName);
        String newPreviewUrl = StringUtils.substringBefore(previewUrl, "?").replace(minioConfig.getUrl(), minioConfig.getPublicUrl());
        return URLDecoder.decode(newPreviewUrl, StandardCharsets.UTF_8);
    }

    /**
     * 上传minio的公共方法（自动生成UUID避免文件名重复)
     *
     * @param file       文件
     * @param filePath   文件路径
     * @param bucketName 桶名
     * @return
     */
//    private String uploadWithUUID(MultipartFile file, String filePath, String bucketName) {
//        if (Objects.isNull(file)) {
//            return StrUtil.EMPTY;
//        }
//        String fileName;
//        // 解码原始文件名
//        fileName = URLDecoder.decode(file.getOriginalFilename(), StandardCharsets.UTF_8);
//        // 核心修改：在原文件名前/后拼接UUID（这里选择在文件名和后缀之间加UUID）
//
//        // 拆分文件名和后缀
//        int lastDotIndex = fileName.lastIndexOf(".");
//        if (lastDotIndex > 0) {
//            // 有后缀：原文件名前缀 + UUID + 后缀
//            fileName = fileName.substring(0, lastDotIndex) + "_" + UUID.randomUUID() + fileName.substring(lastDotIndex);
//        } else {
//            // 无后缀：直接拼接UUID
//            fileName = fileName + "_" + UUID.randomUUID();
//        }
//
//        // 拼接文件路径
//        fileName = StrUtil.format("{}/{}", filePath, fileName);
//
//        InputStream in = null;
//        try {
//            in = file.getInputStream();
//            minioClient.putObject(PutObjectArgs.builder()
//                    .bucket(bucketName)
//                    .object(fileName)
//                    .stream(in, in.available(), -1)
//                    .contentType(file.getContentType())
//                    .build()
//            );
//        } catch (Exception e) {
//            e.printStackTrace();
//        } finally {
//            IOUtils.closeQuietly(in);
//        }
//        String previewUrl = getUrlCommon(fileName, bucketName);
//        String newPreviewUrl = StringUtils.substringBefore(previewUrl, "?").replace(minioConfig.getUrl(), minioConfig.getPublicUrl());
//        return URLDecoder.decode(newPreviewUrl, StandardCharsets.UTF_8);
//    }

    /**
     * description: 通用上传文件（稿件系统用，只上传文件和图片【封面图 稿件配图 审核凭证 附件】）
     *
     * @param file
     * @return: java.lang.String
     */
    public String upload(MultipartFile file, String filePath, String bucketName) {
        String previewUrl = uploadCommon(file, filePath, bucketName);
        System.out.println("previewUrl"+previewUrl);
        // 替换成公网访问地址
        String newPreviewUrl = StringUtils.substringBefore(previewUrl, "?").replace(minioConfig.getUrl(), minioConfig.getPublicUrl());
        System.out.println("newPreviewUrl"+newPreviewUrl);
        return newPreviewUrl;
    }

    /**
     * description: 通用上传文件（上传没有文件名的贴图，用于富文本框）
     *
     * @param file
     * @return: java.lang.String
     */
//    public String uploadWithoutFileName(MultipartFile file, String filePath, String bucketName) {
//        String previewUrl = uploadWithUUID(file, filePath, bucketName);
//        // 替换成公网访问地址
//        String newPreviewUrl = StringUtils.substringBefore(previewUrl, "?").replace(minioConfig.getUrl(), minioConfig.getPublicUrl());
//        return newPreviewUrl;
//    }



//    public String uploadFile(MultipartFile file, String filePath) {
//        String bucketName = minioConfig.getBucketName();
//        InputStream in = null;
//        try {
//            in = file.getInputStream();
//            minioClient.putObject(PutObjectArgs.builder()
//                    .bucket(bucketName)
//                    .object(filePath)
//                    .stream(in, in.available(), -1)
//                    .contentType(file.getContentType())
//                    .build()
//            );
//        } catch (Exception e) {
//            e.printStackTrace();
//        } finally {
//            if (in != null) {
//                try {
//                    in.close();
//                } catch (IOException e) {
//                    e.printStackTrace();
//                }
//            }
//        }
//        return "http://172.16.133.149:9000/" + bucketName + "/" + filePath;
//    }
    /**
     * 同步操作：保存文件到本地临时目录
     */
    public String saveToTempFile(MultipartFile file) {
        try {
            // 创建临时目录
            File tempDirectory = new File(tempDir);
            if (!tempDirectory.exists()) {
                Files.createDirectories(tempDirectory.toPath());
            }

            // 生成唯一临时文件名
            String tempFileName = UUID.randomUUID() + "_" + file.getOriginalFilename();
            String tempFilePath = tempDir + File.separator + tempFileName;
            File tempFile = new File(tempFilePath);

            // 分片写入（避免内存溢出）
            try (InputStream in = file.getInputStream();
                 FileOutputStream out = new FileOutputStream(tempFile)) {
                byte[] buffer = new byte[4 * 1024 * 1024]; // 4MB缓冲区
                int len;
                while ((len = in.read(buffer)) != -1) {
                    out.write(buffer, 0, len);
                }
            }

            log.info("文件已保存到临时目录：{}", tempFilePath);
            return tempFilePath;
        } catch (Exception e) {
            log.error("保存临时文件失败", e);
            throw new RuntimeException("保存临时文件失败：" + e.getMessage());
        }
    }

    /**
     * 异步操作：处理文件（转码、生成缩略图、上传MinIO）
     */
    public FileProcessResult processFileAsync(FileProcessMessage message) {
        File tempInputFile = null;
        File tempOutputFile = null;
        File thumbTempFile = null;
        InputStream uploadInputStream = null;
        FileProcessResult result = new FileProcessResult();
        String bucketName = minioConfig.getBucketName();

        try {
            // 1. 获取临时文件
            tempInputFile = new File(message.getTempFilePath());
            if (!tempInputFile.exists()) {
                throw new FileNotFoundException("临时文件不存在：" + message.getTempFilePath());
            }

            // 2. 判断文件类型
            boolean isVideo = isVideoFile(message.getOriginalFilename(), message.getContentType());
            boolean isImage = isImageFile(message.getOriginalFilename(), message.getContentType());
            boolean needTranscode = false;
            String coverAccessUrl = null;
            // 原始文件名用于前端展示
            String originalFilename = message.getOriginalFilename();
            // 生成唯一标识，仅用于MinIO对象名区分（不影响前端展示名）
            String uniqueId = String.valueOf(System.currentTimeMillis());
            String minioObjectFilename = appendUniqueIdToFilename(originalFilename, uniqueId);
            String targetFilePath = message.getFolderPath() + "/" + minioObjectFilename;

            // 同一目录下文件名唯一：按“最终写入MinIO的对象名”判断，存在则拒绝上传，禁止覆盖
            if (objectExists(bucketName, targetFilePath)) {
                throw new RuntimeException("MinIO中已存在同名对象，禁止覆盖：" + targetFilePath);
            }

            // 3. 视频处理
            if (isVideo) {
                // 检测编码是否需要转码
                needTranscode = isNonH264Codec(tempInputFile.getAbsolutePath());

                // 生成视频封面（使用try-with-resources关闭流）
                String coverFileName = generateThumbFileName(message.getOriginalFilename(), "video_cover");
                thumbTempFile = createCustomTempFile("video_cover_", "jpg");
                // 确保封面生成过程中所有流都被关闭
                try (FileInputStream videoInputStream = new FileInputStream(tempInputFile)) {
                    generateVideoCover(tempInputFile.getAbsolutePath(), thumbTempFile);
                }
                coverAccessUrl = uploadThumbToMinIO(thumbTempFile, coverFileName);
                log.info("视频封面已上传：{}", coverAccessUrl);

                // 转码处理
                if (needTranscode) {
                    tempOutputFile = createCustomTempFile("video_h264_output_", "mp4");
                    transcodeToH264(tempInputFile.getAbsolutePath(), tempOutputFile.getAbsolutePath());
                    uploadInputStream = new FileInputStream(tempOutputFile);
                    targetFilePath = adjustOutputFilePath(targetFilePath, "mp4");
                } else {
                    uploadInputStream = new FileInputStream(tempInputFile);
                }

                // 4. 图片处理（核心修复：关闭FileInputStream）
            } else if (isImage) {
                String thumbFileName = generateThumbFileName(message.getOriginalFilename(), "image_thumb");
                thumbTempFile = createCustomTempFile("image_thumb_", getFileSuffix(message.getOriginalFilename()));

                // 关键：用try-with-resources包裹FileInputStream，确保流自动关闭
                try (FileInputStream inputStream = new FileInputStream(tempInputFile)) {
                    generateImageThumbnail(inputStream, thumbTempFile);
                }

                coverAccessUrl = uploadThumbToMinIO(thumbTempFile, thumbFileName);
                log.info("图片缩略图已上传：{}", coverAccessUrl);

                // 原文件流（后续上传用，finally中关闭）
                uploadInputStream = new FileInputStream(tempInputFile);

                // 5. 其他文件
            } else {
                uploadInputStream = new FileInputStream(tempInputFile);
            }

            // 6. 上传主文件到MinIO
            String contentType = getContentType(message, needTranscode);
            long streamLength = needTranscode ? tempOutputFile.length() : tempInputFile.length();

            PutObjectArgs.Builder putBuilder = PutObjectArgs.builder()
                    .bucket(bucketName)
                    .object(targetFilePath)
                    .contentType(contentType);

            if (streamLength > MINIO_MIN_PART_SIZE) {
                putBuilder.stream(uploadInputStream, streamLength, MINIO_MIN_PART_SIZE);
            } else {
                putBuilder.stream(uploadInputStream, streamLength, -1);
            }

            minioClient.putObject(putBuilder.build());

            // 7. 构建结果
            String fileAccessUrl = "http://172.16.133.149:9000" + "/" + bucketName + "/" + targetFilePath;
            result.setFileAccessUrl(fileAccessUrl);
            result.setCoverAccessUrl(coverAccessUrl);
            result.setSuccess(true);
            result.setMessage("文件处理成功");

            log.info("文件异步处理完成：{}", fileAccessUrl);

            // 更新数据库状态
            FilePathMapping mapping = new FilePathMapping();
            mapping.setId((int)message.getFileMappingId());
            mapping.setMinioPath(result.getFileAccessUrl());
            mapping.setCoverPath(result.getCoverAccessUrl());
            filePathMappingService.updateFilePathMapping(mapping);

            return result;

        } catch (Exception e) {
            log.error("文件异步处理失败", e);
            result.setSuccess(false);
            result.setMessage("处理失败：" + e.getMessage());
            return result;

        } finally {
            // 1. 关闭所有显式声明的流（核心：确保uploadInputStream关闭）
            if (uploadInputStream != null) {
                try {
                    uploadInputStream.close();
                    log.debug("上传流已关闭");
                } catch (IOException e) {
                    log.warn("关闭上传输入流失败", e);
                }
            }

            // 2. 额外保障：强制释放文件句柄（针对Windows系统）
            System.gc();
            System.runFinalization();

            // 3. 删除临时文件（调用你修改后的deleteTempFile方法）
            log.debug("开始删除临时文件");
            //删除临时文件
            deleteTempFile(tempInputFile);
            //删除转码后文件
            deleteTempFile(tempOutputFile);
            //删除封面缩略图
            deleteTempFile(thumbTempFile);

            // 4. 目录删除：仅当目录为空时才标记删除，避免无效操作
            if (tempInputFile != null) {
                File parentDir = tempInputFile.getParentFile().getParentFile();
                if (parentDir != null && parentDir.exists()) {
                    // 检查目录是否为空
                    File[] files = parentDir.listFiles();
                    if (files != null && files.length == 0) {
                        parentDir.deleteOnExit();
                    }
                }
            }
        }
    }



    @Override
    public FilePathMapping uploadFile(MultipartFile file, String filePath) {
        System.out.println("filePath"+filePath);
        String bucketName = minioConfig.getBucketName();
        String thumbUrl = null;
        try {
            // 前置检查：文件为空
            if (file.isEmpty()) {
                throw new IllegalArgumentException("上传文件不能为空");
            }

            // 检查MinIO桶是否存在，不存在则创建
            if (!minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucketName).build())) {
                minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucketName).build());
            }
            // 检查MinIO封面/缩略图桶是否存在，不存在则创建
            if (!minioClient.bucketExists(BucketExistsArgs.builder().bucket(coverBucketName).build())) {
                minioClient.makeBucket(MakeBucketArgs.builder().bucket(coverBucketName).build());
            }

            // 1. 判断文件类型
            boolean isVideo = isVideoFile(file.getOriginalFilename(), file.getContentType());
            boolean isImage = isImageFile(file.getOriginalFilename(), file.getContentType());

            // ========== 视频文件处理：异步生成封面和转码 ==========
            if (isVideo) {
                // 创建临时文件保存上传的视频
                File tempInputFile = createCustomTempFile("video_input_", getFileSuffix(file.getOriginalFilename()));

                // 写入临时文件
                try (InputStream fileIn = file.getInputStream();
                     FileOutputStream tempOut = new FileOutputStream(tempInputFile)) {
                    byte[] buffer = new byte[1024 * 1024];
                    int len;
                    while ((len = fileIn.read(buffer)) != -1) {
                        tempOut.write(buffer, 0, len);
                    }
                }

                // 检测是否需要转码
                boolean needTranscode = isNonH264Codec(tempInputFile.getAbsolutePath());

                // 生成唯一文件名用于存储
                String fileName = generateUniqueFileName(file.getOriginalFilename());
                fileName = StrUtil.format("{}/{}", filePath, fileName);

                FilePathMapping filePathMapping = new FilePathMapping();
                asyncMediaProcessService.processVideoWithThumbnailAsync(
                        tempInputFile, fileName, bucketName, file.getOriginalFilename(), needTranscode);
                String accessUrl = "http://172.16.133.149:9000/" + bucketName + "/" + filePath;
                // 封装返回结果
                filePathMapping.setLocalPath(accessUrl);
//                filePathMapping.setCoverPath(thumbUrl);
                return filePathMapping;
            }

            // ========== 图片文件处理：异步生成缩略图 ==========
            else if (isImage) {
                // 生成唯一文件名用于存储
                String fileName = generateUniqueFileName(file.getOriginalFilename());
                fileName = StrUtil.format("{}/{}", filePath, fileName);
                String accessUrl = "http://172.16.133.149:9000/" + bucketName + "/" + filePath;
                asyncMediaProcessService.processImageThumbnailAsync(file, file.getOriginalFilename(), coverBucketName);
                // 直接上传原图
                try (InputStream in = file.getInputStream()) {
                    minioClient.putObject(PutObjectArgs.builder()
                            .bucket(bucketName)
                            .object(fileName)
                            .stream(in, in.available(), -1)
                            .contentType(file.getContentType())
                            .build()
                    );
                }
//                thumbUrl = future.join();
                // 封装返回结果
                FilePathMapping filePathMapping = new FilePathMapping();
                filePathMapping.setLocalPath(accessUrl);
//                filePathMapping.setCoverPath(thumbUrl);
                return filePathMapping;
            }

            // ========== 其他文件处理：直接上传 ==========
            else {
                // 非视频/图片文件，直接上传
                String fileName = generateUniqueFileName(file.getOriginalFilename());
                fileName = StrUtil.format("{}/{}", filePath, fileName);

                try (InputStream in = file.getInputStream()) {
                    minioClient.putObject(PutObjectArgs.builder()
                            .bucket(bucketName)
                            .object(fileName)
                            .stream(in, in.available(), -1)
                            .contentType(file.getContentType())
                            .build()
                    );
                }
                String accessUrl = "http://172.16.133.149:9000/" + bucketName + "/" + filePath;
                // 封装返回结果
                FilePathMapping filePathMapping = new FilePathMapping();
                filePathMapping.setLocalPath(accessUrl);
                return filePathMapping;


            }
//            // 生成访问地址
//            String accessUrl = "http://172.16.133.149:9000/" + bucketName + "/" + filePath;
//
//            // 封装返回结果
//            FilePathMapping filePathMapping = new FilePathMapping();
//            filePathMapping.setLocalPath(accessUrl);
//            filePathMapping.setCoverPath(thumbUrl);
//            return filePathMapping;

        } catch (Exception e) {
            System.err.println("文件处理失败：" + e.getMessage());
            e.printStackTrace();
            throw new RuntimeException("文件处理失败：" + e.getMessage(), e);
        }
    }
    /**
     * 递归删除目录及文件
     */
    private void deleteDirectory(File file) {
        if (file == null || !file.exists()) {
            return;
        }
        if (file.isDirectory()) {
            File[] files = file.listFiles();
            if (files != null) {
                for (File f : files) {
                    deleteDirectory(f);
                }
            }
        }
        boolean del = file.delete();
        if(!del){
            file.deleteOnExit();
        }
    }

    // 辅助方法：生成唯一文件名
    private String generateUniqueFileName(String originalFileName) {
        String fileName = URLDecoder.decode(originalFileName, StandardCharsets.UTF_8);
        int lastDotIndex = fileName.lastIndexOf(".");
        if (lastDotIndex > 0) {
            // 有后缀：原文件名前缀 + 时间戳 + UUID + 后缀
            String prefix = fileName.substring(0, lastDotIndex);
            String suffix = fileName.substring(lastDotIndex);
            return prefix + "_" + System.currentTimeMillis() + "_" +
                    UUID.randomUUID().toString().substring(0, 8) + suffix;
        } else {
            // 无后缀：直接拼接时间戳和UUID
            return fileName + "_" + System.currentTimeMillis() + "_" +
                    UUID.randomUUID().toString().substring(0, 8);
        }
    }

    /**
     * 判断是否为图片文件
     */
    public static boolean isImageFile(String fileName, String contentType) {
        // 优先通过ContentType判断
//        if (contentType != null && contentType.startsWith("image/")) {
//            return true;
//        }
        // 兜底：通过文件后缀判断
        if (fileName != null) {
            String suffix = getFileSuffix(fileName).toLowerCase();
            return SUPPORTED_IMAGE_SUFFIX.contains(suffix);
        }
        return false;
    }

    /**
     * 生成缩略图/封面文件名（避免重复）
     * @param originalFileName 原文件名
     * @param type 类型（image_thumb/video_cover）
     * @return 拼接后的文件名
     */
    public String generateThumbFileName(String originalFileName, String type) {
        String fileNamePrefix = originalFileName.substring(0, originalFileName.lastIndexOf("."));
        String suffix = type.equals("image_thumb") ? getFileSuffix(originalFileName) : "jpg";
        String uuid = UUID.randomUUID().toString().substring(0, 8);
//        return fileNamePrefix + "_" + type + "_" + uuid + "." + suffix;
        return fileNamePrefix+ "." + suffix;
    }

    /**
     * 生成图片缩略图（基于Thumbnails工具）
     */
//    public void generateImageThumbnail(InputStream imageInputStream, File targetFile) throws IOException {
//        Thumbnails.of(imageInputStream)
//                .size(THUMBNAIL_WIDTH, THUMBNAIL_HEIGHT) // 等比例缩放
//                .keepAspectRatio(true) // 保持宽高比（避免拉伸）
//                .outputQuality(THUMBNAIL_QUALITY) // 压缩质量
//                .outputFormat(getFileSuffix(targetFile.getName())) // 输出格式与原图片一致
//                .toFile(targetFile);
//    }
    public void generateImageThumbnail(InputStream imageInputStream, File targetFile) {
        // 缓存原图字节数组（流只能读一次）
        byte[] originalImageBytes;
        try {
            originalImageBytes = imageInputStream.readAllBytes();
        } catch (IOException e) {
            // 读取原图失败，直接终止
            return;
        }

        try (InputStream inputStream = new ByteArrayInputStream(originalImageBytes)) {
            // 正常生成缩略图
            Thumbnails.of(inputStream)
                    .size(THUMBNAIL_WIDTH, THUMBNAIL_HEIGHT)
                    .keepAspectRatio(true)
                    .outputQuality(THUMBNAIL_QUALITY)
                    .outputFormat(getFileSuffix(targetFile.getName()))
                    .toFile(targetFile);
        } catch (Exception e) {
            // 兜底逻辑：直接写入原图
            try {
                Files.write(targetFile.toPath(), originalImageBytes);
            } catch (IOException ex) {
                // 兜底也失败，打印日志，不向外抛错
                ex.printStackTrace();
            }
        }
    }
    /**
     * 生成视频封面（截取第一帧）
     */
    public void generateVideoCover(String videoPath, File coverFile) throws Exception {
        FFmpegFrameGrabber grabber = null;
        Java2DFrameConverter converter = new Java2DFrameConverter();
        try {
            grabber = new FFmpegFrameGrabber(videoPath);
            grabber.start();

            // 截取第一帧（frameNumber=0）
            Frame frame = grabber.grabImage();
            if (frame == null) {
                throw new RuntimeException("视频无有效帧，无法生成封面");
            }

            // 转换为BufferedImage并写入文件
            BufferedImage bufferedImage = converter.convert(frame);
            ImageIO.write(bufferedImage, "jpg", coverFile);

        } finally {
            if (grabber != null) {
                grabber.stop();
                grabber.release();
            }
        }
    }

    /**
     * 上传缩略图/封面至MinIO的cover桶
     */
    public String uploadThumbToMinIO(File thumbFile, String thumbFileName) throws Exception {
        // 追加时间戳，避免封面/缩略图对象名冲突
        String finalThumbFileName = appendUniqueIdToFilename(thumbFileName, String.valueOf(System.currentTimeMillis()));
        try (FileInputStream thumbInputStream = new FileInputStream(thumbFile)) {
            long thumbFileSize = thumbFile.length();
            PutObjectArgs.Builder thumbPutBuilder = PutObjectArgs.builder()
                    .bucket(coverBucketName)
                    .object(finalThumbFileName)
                    .contentType(getThumbContentType(finalThumbFileName));

            // 适配MinIO分块大小（缩略图/封面通常很小，单块上传）
            if (thumbFileSize > MINIO_MIN_PART_SIZE) {
                thumbPutBuilder.stream(thumbInputStream, thumbFileSize, MINIO_MIN_PART_SIZE);
            } else {
                thumbPutBuilder.stream(thumbInputStream, thumbFileSize, -1);
            }

            minioClient.putObject(thumbPutBuilder.build());
            // 生成缩略图/封面访问地址
            String thumbAccessUrl = "http://172.16.133.149:9000/" + coverBucketName + "/" + finalThumbFileName;
            System.out.println("缩略图/封面访问地址：" + thumbAccessUrl);
            return thumbAccessUrl;
        }
    }

    /**
     * 获取缩略图/封面的Content-Type
     */
    public String getThumbContentType(String fileName) {
        String suffix = getFileSuffix(fileName).toLowerCase();
        if (suffix.equals("jpg") || suffix.equals("jpeg")) {
            return "image/jpeg";
        } else if (suffix.equals("png")) {
            return "image/png";
        } else if (suffix.equals("gif")) {
            return "image/gif";
        } else if (suffix.equals("webp")) {
            return "image/webp";
        } else {
            return "application/octet-stream";
        }
    }

    /**
     * 获取主文件的Content-Type
     */
    public String getContentType(FileProcessMessage message, boolean needTranscode) {
        if (needTranscode) {
            return "video/mp4";
        }
        return message.getContentType() != null ? message.getContentType() : "application/octet-stream";
    }

    /**
     * 获取文件流长度
     */
    public long getStreamLength(MultipartFile file, File tempOutputFile, File tempInputFile, boolean isVideo, boolean needTranscode) {
        if (needTranscode) {
            return tempOutputFile.length();
        } else if (isVideo && !needTranscode) {
            return tempInputFile.length();
        } else {
            return file.getSize();
        }
    }

    /**
     * 判断是否为视频文件
     */
    public static boolean isVideoFile(String fileName, String contentType) {
        // 优先通过ContentType判断
        if (contentType != null && contentType.startsWith("video/")) {
            String suffix = getFileSuffix(fileName).toLowerCase();
            return SUPPORTED_VIDEO_SUFFIX.contains(suffix);
        }
        // 兜底：通过文件后缀判断
        if (fileName != null) {
            String suffix = getFileSuffix(fileName).toLowerCase();
            return SUPPORTED_VIDEO_SUFFIX.contains(suffix);
        }
        return false;
    }

    /**
     * 检测视频是否为非H264编码
     */
    public boolean isNonH264Codec(String videoPath) {
        FFmpegFrameGrabber grabber = null;
        try {
            grabber = new FFmpegFrameGrabber(videoPath);
            grabber.start();

            // 检查是否有视频流
            int videoCodecId = grabber.getVideoCodec();
            if (videoCodecId == 0) {
                System.err.println("视频文件无有效视频流：" + videoPath);
                return false; // 无视频流不转码
            }

            // 转换编码名称
            String codecName = avcodec.avcodec_get_name(videoCodecId).getString("UTF-8");
            System.out.println("视频编码ID：" + videoCodecId + "，编码名称：" + codecName);

            // 判断是否为非H264编码（只要不是H264就需要转码）
            boolean isH264 = videoCodecId == avcodec.AV_CODEC_ID_H264;
            if (!isH264) {
                System.out.println("检测到非H264编码视频，需要转码：" + videoPath);
            }
            return !isH264;

        } catch (Exception e) {
            System.err.println("检测视频编码失败：" + e.getMessage());
            e.printStackTrace();
            // 编码检测失败时，默认转码（保证兼容性）
            return true;
        } finally {
            if (grabber != null) {
                try {
                    grabber.stop();
                    grabber.release();
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        }
    }
    /**
     * 转H264编码
     */
    public void transcodeToH264(String inputPath, String outputPath) throws Exception {
        FFmpegFrameGrabber grabber = null;
        FFmpegFrameRecorder recorder = null;

        try {
            grabber = new FFmpegFrameGrabber(inputPath);
            grabber.start();

            recorder = new FFmpegFrameRecorder(outputPath,
                    grabber.getImageWidth(),
                    grabber.getImageHeight(),
                    grabber.getAudioChannels());

            // H264编码配置（保证兼容性）
            recorder.setVideoCodec(avcodec.AV_CODEC_ID_H264);
            recorder.setVideoBitrate(6000000); // 6Mbps补偿质量
            recorder.setFrameRate(grabber.getFrameRate());
            recorder.setPixelFormat(avutil.AV_PIX_FMT_YUV420P); // 兼容所有播放器
            recorder.setAudioCodec(avcodec.AV_CODEC_ID_AAC); // 音频转AAC
            recorder.setAudioBitrate(128000);
            recorder.setSampleRate(grabber.getSampleRate());

            // 编码优化参数
            recorder.setOption("preset", "medium");
            recorder.setOption("crf", "23");
            recorder.setOption("tune", "zerolatency");
            recorder.setOption("profile:v", "main");

            recorder.start();

            // 逐帧转码
            Frame frame;
            int frameCount = 0;
            while ((frame = grabber.grab()) != null) {
                recorder.record(frame);
                frameCount++;
                if (frameCount % 100 == 0) {
                    System.out.println("转码进度：已处理" + frameCount + "帧");
                }
            }
            System.out.println("转码完成，总帧数：" + frameCount);

        } finally {
            // 释放资源（避免内存泄漏）
            if (recorder != null) {
                try {
                    recorder.stop();
                    recorder.release();
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
            if (grabber != null) {
                try {
                    grabber.stop();
                    grabber.release();
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        }
    }

    /**
     * 创建自定义临时文件
     */
    private File createCustomTempFile(String prefix, String suffix) throws IOException {
        File tempDir = new File(this.tempDir);
//        if (!tempDir.exists()) {
//            Files.createDirectories(tempDir.toPath());
//        }
        if (suffix == null || suffix.trim().isEmpty()) {
            suffix = "tmp";
        }
        File tempFile = File.createTempFile(prefix, "." + suffix, tempDir);
        tempFile.deleteOnExit(); // 标记JVM退出时删除
        return tempFile;
    }

    /**
     * 获取文件后缀
     */
    private static String getFileSuffix(String fileName) {
        if (fileName == null || !fileName.contains(".")) {
            return "";
        }
        return fileName.substring(fileName.lastIndexOf(".") + 1);
    }

    /**
     * 调整输出文件路径后缀为mp4
     */
    public String adjustOutputFilePath(String originalPath, String targetSuffix) {
        if (originalPath == null || originalPath.isEmpty()) {
            return "video/" + System.currentTimeMillis() + "." + targetSuffix;
        }
        int lastDotIndex = originalPath.lastIndexOf(".");
        if (lastDotIndex != -1) {
            return originalPath.substring(0, lastDotIndex + 1) + targetSuffix;
        } else {
            return originalPath + "." + targetSuffix;
        }
    }

    /**
     * 删除临时文件（容错处理，带失败原因输出）
     */
    public void deleteTempFile(File tempFile) {
        // 空值校验
        if (tempFile == null) {
            System.err.println("临时文件对象为null，无法执行删除操作");
            return;
        }

        Path filePath = Paths.get(tempFile.getAbsolutePath());

        // 文件不存在校验
        if (!Files.exists(filePath)) {
            System.out.println("临时文件不存在，无需删除：" + tempFile.getAbsolutePath());
            return;
        }

        try {
            // 尝试删除文件/目录（Files.delete支持文件和空目录，非空目录需递归删除）
            if (Files.isDirectory(filePath)) {
                // 递归删除非空目录
                deleteDirectoryRecursively(filePath);
            } else {
                // 先尝试取消只读属性（解决权限问题）
                tempFile.setWritable(true);
                Files.delete(filePath);
            }
            System.out.println("临时文件已删除：" + tempFile.getAbsolutePath());
        } catch (IOException e) {
            // 捕获具体异常，输出详细失败原因
            String failureReason = getDeleteFailureReason(e);
            System.err.println("临时文件删除失败：" + tempFile.getAbsolutePath()
                    + "，失败原因：" + failureReason);

            // 标记JVM退出时删除，作为兜底方案
            tempFile.deleteOnExit();
            System.err.println("已标记JVM退出时清理该文件：" + tempFile.getAbsolutePath());
        }
    }

    /**
     * 递归删除目录及其中所有内容
     * @param dirPath 目录路径
     * @throws IOException 删除过程中出现IO异常
     */
    private void deleteDirectoryRecursively(Path dirPath) throws IOException {
        if (Files.isDirectory(dirPath)) {
            // 遍历目录下所有文件/子目录
            Files.list(dirPath).forEach(path -> {
                try {
                    if (Files.isDirectory(path)) {
                        deleteDirectoryRecursively(path);
                    } else {
                        // 删除文件前取消只读属性
                        File file = path.toFile();
                        file.setWritable(true);
                        Files.delete(path);
                    }
                } catch (IOException e) {
                    throw new RuntimeException("删除子文件/目录失败：" + path, e);
                }
            });
        }
        // 删除空目录
        Files.delete(dirPath);
    }

    /**
     * 解析删除失败的具体原因
     * @param e 捕获的IO异常
     * @return 可读的失败原因描述
     */
    private String getDeleteFailureReason(IOException e) {
        String exceptionName = e.getClass().getSimpleName();
        return switch (exceptionName) {
            case "NoSuchFileException" -> "文件不存在（可能已被其他进程删除）";
            case "AccessDeniedException" -> "权限不足（文件被锁定/只读/操作系统权限限制）";
            case "DirectoryNotEmptyException" -> "目录非空（需先删除目录内所有文件/子目录）";
            case "FileAlreadyExistsException" -> "文件已存在且无法覆盖（罕见，通常是路径冲突）";
            case "FileSystemException" -> "文件系统异常（文件被其他进程占用/磁盘错误）";
            default -> "未知IO错误：" + e.getMessage();
        };
    }
    /**
     * description: 下载文件
     *
     * @param fileName
     * @return: org.springframework.http.ResponseEntity<byte [ ]>
     */
    public ResponseEntity<byte[]> download(String fileName) {
        ResponseEntity<byte[]> responseEntity = null;
        InputStream in = null;
        ByteArrayOutputStream out = null;
        try {
            in = minioClient.getObject(GetObjectArgs.builder().bucket(minioConfig.getBucketName()).object(fileName).build());
            out = new ByteArrayOutputStream();
            IOUtils.copy(in, out);
            //封装返回值
            byte[] bytes = out.toByteArray();
            HttpHeaders headers = new HttpHeaders();
            File file = new File(fileName);
            String name = file.getName();
            try {
                headers.add("Content-Disposition", "attachment;filename="
                        + URLEncoder.encode(name, "UTF-8"));
            } catch (UnsupportedEncodingException e) {
                e.printStackTrace();
            }
            headers.setContentLength(bytes.length);
            headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
            headers.setAccessControlExposeHeaders(Arrays.asList("*"));
            responseEntity = new ResponseEntity<byte[]>(bytes, headers, HttpStatus.OK);
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            try {
                if (in != null) {
                    try {
                        in.close();
                    } catch (IOException e) {
                        e.printStackTrace();
                    }
                }
                if (out != null) {
                    out.close();
                }
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        return responseEntity;
    }

    /**
     * 获取文件预览链接
     *
     * @param objectName
     * @return
     */
    public String getPreviewUrl(String objectName) {
        return getUrlCommon(objectName, minioConfig.getBucketName());
    }

    private String getUrlCommon(String objectName, String bucketName) {
        String previewUrl = "";
        try {
            previewUrl = minioClient.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                    .method(Method.GET)
                    .bucket(bucketName)
                    .object(objectName)
                    .build());
            log.info("文件预览链接{}",previewUrl);
        } catch (Exception e) {
            log.error("获取文件预览外链失败{}", e.getMessage());
            return previewUrl;
        }
        String encodedPath;
        try {
            encodedPath = URLDecoder.decode(previewUrl, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new RuntimeException(e);
        }
        return encodedPath;
    }

    /**
     * 查看文件对象
     *
     * @param bucketName 存储bucket名称
     * @return 存储bucket内文件对象信息
     */
    public List<ObjectItem> listObjects(String bucketName) {
        Iterable<Result<Item>> results = minioClient.listObjects(
                ListObjectsArgs.builder().bucket(bucketName).build());
        List<ObjectItem> objectItems = new ArrayList<>();
        try {
            for (Result<Item> result : results) {
                Item item = result.get();
                ObjectItem objectItem = new ObjectItem();
                objectItem.setObjectName(item.objectName());
                objectItem.setSize(item.size());
                objectItems.add(objectItem);
            }
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
        return objectItems;
    }

    /**
     * 批量删除文件对象
     *
     * @param objects 对象名称集合
     */
    public Boolean removeObjects(List<String> objects) {
        try {
            List<DeleteObject> dos = objects.stream().map(e -> new DeleteObject(e)).collect(Collectors.toList());
            Iterable<Result<DeleteError>> results = minioClient.removeObjects(RemoveObjectsArgs.builder().bucket(minioConfig.getBucketName()).objects(dos).build());
            Iterator<Result<DeleteError>> iterator = results.iterator();
            iterator.hasNext();
            return true;
        } catch (Exception exception) {
            return false;
        }
    }


}
