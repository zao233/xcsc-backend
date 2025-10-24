package com.atcdi.xcsc.service.impl;

import cn.hutool.core.util.StrUtil;
import com.atcdi.xcsc.domain.ObjectItem;
import com.atcdi.xcsc.service.ISysFileService;
import com.atcdi.xcsc.util.MinioConfig;
import io.minio.*;
import io.minio.http.Method;
import io.minio.messages.DeleteError;
import io.minio.messages.DeleteObject;
import io.minio.messages.Item;
import org.apache.commons.compress.utils.IOUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.poi.ss.usermodel.Workbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.*;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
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
        fileName = StrUtil.format("{}/{}", filePath, fileName);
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
     * description: 上传文件
     *
     * @param file
     * @return: java.lang.String
     */
    public String upload(MultipartFile file, String filePath) {
        String previewUrl = uploadCommon(file, filePath, minioConfig.getBucketName());
        String newPreviewUrl = StringUtils.substringBefore(previewUrl, "?").replace(minioConfig.getUrl(), minioConfig.getPublicUrl());
        return newPreviewUrl;
    }


    @Override
    public String uploadFile(MultipartFile file, String filePath) {
        String bucketName = minioConfig.getBucketName();
        InputStream in = null;
        try {
            in = file.getInputStream();
            minioClient.putObject(PutObjectArgs.builder()
                    .bucket(bucketName)
                    .object(filePath)
                    .stream(in, in.available(), -1)
                    .contentType(file.getContentType())
                    .build()
            );
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (IOException e) {
                    e.printStackTrace();
                }
            }
        }
        return "http://172.16.133.149:9000/" + bucketName + "/" + filePath;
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
