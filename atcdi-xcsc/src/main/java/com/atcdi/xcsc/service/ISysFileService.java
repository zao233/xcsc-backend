package com.atcdi.xcsc.service;

import com.atcdi.xcsc.domain.FilePathMapping;
import com.atcdi.xcsc.domain.FileProcessMessage;
import com.atcdi.xcsc.domain.FileProcessResult;
import com.atcdi.xcsc.domain.ObjectItem;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.security.NoSuchAlgorithmException;
import java.util.List;

/**
 * 文件上传接口
 *
 * @author Alex
 */
public interface ISysFileService {
    /**
     * 文件上传接口
     *
     * @param filePath 上传的文件
     * @return 访问地址
     * @throws Exception
     */
    String upload(MultipartFile multipartFile, String filePath, String bucketName);

//    String uploadWithoutFileName(MultipartFile multipartFile, String filePath, String bucketName);

    FilePathMapping uploadFile(MultipartFile file, String filePath);
    /**
     * 同步操作：保存文件到本地临时目录
     */
    String saveToTempFile(MultipartFile file);
    /**
     * 异步操作：处理文件（转码、生成缩略图、上传MinIO）
     */
    FileProcessResult processFileAsync(FileProcessMessage message);
    /**
     * description: 判断bucket是否存在，不存在则创建
     *
     * @return: void
     */
    Boolean existBucket(String name);

    /**
     * 创建存储bucket
     *
     * @param bucketName 存储bucket名称
     * @return Boolean
     */
    public Boolean makeBucket(String bucketName);

    /**
     * 删除存储bucket
     *
     * @param bucketName 存储bucket名称
     * @return Boolean
     */
    public Boolean removeBucket(String bucketName);

    /**
     * description: 下载文件
     *
     * @param fileName
     * @return: org.springframework.http.ResponseEntity<byte [ ]>
     */
    public ResponseEntity<byte[]> download(String fileName);

    /**
     * 获取文件预览链接
     *
     * @param objectName
     * @return
     */
    public String getPreviewUrl(String objectName);

    /**
     * 查看文件对象
     *
     * @param bucketName 存储bucket名称
     * @return 存储bucket内文件对象信息
     */
    public List<ObjectItem> listObjects(String bucketName);

    /**
     * 批量删除文件对象
     *
     * @param objects 对象名称集合
     */
    public Boolean removeObjects(List<String> objects);

    public boolean isSameFile(MultipartFile multipartFile,
                              String objectName)
            throws IOException, NoSuchAlgorithmException;
}
