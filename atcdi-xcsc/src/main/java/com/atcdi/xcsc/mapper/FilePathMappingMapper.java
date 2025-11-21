package com.atcdi.xcsc.mapper;

import com.atcdi.xcsc.domain.FilePathMapping;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 文件Mapper接口
 *
 * @author atcdi
 * @date 2025-09-26
 */
@Mapper
public interface FilePathMappingMapper {
    /**
     * 查询文件
     *
     * @param id 文件主键
     * @return 文件
     */
    public FilePathMapping selectFilePathMappingById(Long id);

    /**
     * 查询文件列表
     *
     * @param FilePathMapping 文件
     * @return 文件集合
     */
    public List<FilePathMapping> selectFilePathMappingList(FilePathMapping FilePathMapping);

    public List<FilePathMapping> selectFilePathMappingWithOutAnnotation(FilePathMapping FilePathMapping);

    /**
     * 新增文件
     *
     * @param FilePathMapping 文件
     * @return 结果
     */
    public int insertFilePathMapping(FilePathMapping FilePathMapping);

    public int insertBatchFilePathMapping(@Param("filePathMappingList") List<FilePathMapping> filePathMappingList);

    /**
     * 修改文件
     *
     * @param FilePathMapping 文件
     * @return 结果
     */
    public int updateFilePathMapping(FilePathMapping FilePathMapping);

    /**
     * 删除文件
     *
     * @param id 文件主键
     * @return 结果
     */
    public int deleteFilePathMappingById(Long id);

    /**
     * 删除文件
     *
     * @param folderId 文件夹主键
     * @return 结果
     */
    public int deleteFilePathMappingByFolderIds(String[] folderId);

    List<String> selectMinioPathMappingByFolderIds(String[] folderIds);

    /**
     * 批量删除文件
     *
     * @param ids 需要删除的数据主键集合
     * @return 结果
     */
    public int deleteFilePathMappingByIds(Long[] ids);

    List<String> selectMinioPathMappingByIds(Long[] ids);

    List<FilePathMapping> selectFilePathMappingByIds(Long[] idList);
}
