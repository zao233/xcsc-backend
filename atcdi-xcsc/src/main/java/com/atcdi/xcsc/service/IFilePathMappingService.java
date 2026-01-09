package com.atcdi.xcsc.service;

import com.atcdi.common.core.domain.entity.SysUser;
import com.atcdi.xcsc.domain.FilePathMapping;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 文件Service接口
 *
 * @author atcdi
 * @date 2025-09-26
 */
public interface IFilePathMappingService {
    /**
     * 查询文件
     *
     * @param id 文件主键
     * @return 文件
     */
    public FilePathMapping selectFilePathMappingById(Long id);
    /**
     * 查询文件
     *
     * @param ids 文件主键
     * @return 文件
     */
    public List<String> selectMinioPathMappingByIds(Long[] ids);

    /**
     * 查询文件列表
     *
     * @param FilePathMapping 文件
     * @return 文件集合
     */
    public List<FilePathMapping> selectFilePathMappingList(FilePathMapping FilePathMapping);

//    /**
//     * 首页分组查询文件列表
//     *
//     * @param FilePathMapping 文件
//     * @return 文件集合
//     */
//    public Map<LocalDate, List<FilePathMapping>> selectFilePathMappingMap(FilePathMapping FilePathMapping);

    /**
     * 批量标注效果
     *
     * @return 文件集合
     */
    public List<FilePathMapping> BatchAiAnnotationByFilePathMapping(FilePathMapping filePathMapping);

    /**
     * 新增文件
     *
     * @param FilePathMapping 文件
     * @return 结果
     */
    public int insertFilePathMapping(FilePathMapping FilePathMapping);

    /**
     * 批量新增文件
     *
     * @param filePathMappingList 文件
     * @return 结果
     */
    public int insertBatchFilePathMapping(List<FilePathMapping> filePathMappingList);

    /**
     * 修改文件
     *
     * @param FilePathMapping 文件
     * @return 结果
     */
    public int updateFilePathMapping(FilePathMapping FilePathMapping);

    /**
     * 批量删除文件
     *
     * @param ids 需要删除的文件主键集合
     * @return 结果
     */
    public int deleteFilePathMappingByIds(Long[] ids);

    /**
     * 删除文件信息
     *
     * @param id 文件主键
     * @return 结果
     */
    public int deleteFilePathMappingById(Long id);

    /**
     * 根据id批量查询
     *
     * @param idList
     * @return 结果
     */
    List<FilePathMapping> selectFilePathMappingByIds(Long[] idList);

    /**
     * 首页分组查询文件列表
     *
     * @return 文件集合
     */
    Map<LocalDate, List<FilePathMapping>> selectIndexFileMap(int days, int limitPerDay, SysUser user);
}
