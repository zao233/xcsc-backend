package com.atcdi.xcsc.service;

import com.atcdi.common.core.domain.entity.SysUser;
import com.atcdi.xcsc.domain.FilePathMapping;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 文件 Service 接口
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
    FilePathMapping selectFilePathMappingById(Long id);

    /**
     * 查询文件
     *
     * @param ids 文件主键
     * @return 文件
     */
    List<String> selectMinioPathMappingByIds(Long[] ids);

    /*
     * 根据文件夹 id 查询文件列表
     *  @param folderId 文件夹 id
     */
    List<FilePathMapping> selectFilePathMappingListByFolderId(String folderId);

    /**
     * 查询文件列表
     *
     * @param FilePathMapping 文件
     * @return 文件集合
     */
    List<FilePathMapping> selectFilePathMappingList(FilePathMapping FilePathMapping);

    /**
     * 查询文件总数（同 /file/list 权限过滤逻辑）
     */
    long countFilePathMapping(FilePathMapping filePathMapping);

    /**
     * 根据部门 id 统计素材数量（沿用 /file/list 权限过滤逻辑）
     * 统计口径：部门 (deptId) -> 该部门/companyId 归属的所有文件夹 -> file_path_mapping 数量
     * 超级管理员/STUDIO：不做权限过滤（仍按 deptId 统计）
     */
    long countFilePathMappingByDeptId(Long deptId);

    /**
     * 批量标注效果
     *
     * @return 文件集合
     */
    List<FilePathMapping> BatchAiAnnotationByFilePathMapping(FilePathMapping filePathMapping);

    /**
     * 新增文件
     *
     * @param FilePathMapping 文件
     * @return 结果
     */
    int insertFilePathMapping(FilePathMapping FilePathMapping) throws Exception;

    /**
     * 批量新增文件
     *
     * @param filePathMappingList 文件
     * @return 结果
     */
    int insertBatchFilePathMapping(List<FilePathMapping> filePathMappingList) throws Exception;

    /**
     * 修改文件
     *
     * @param FilePathMapping 文件
     * @return 结果
     */
    int updateFilePathMapping(FilePathMapping FilePathMapping) throws Exception;

    /**
     * 批量删除文件
     *
     * @param ids 需要删除的文件主键集合
     * @return 结果
     */
    int deleteFilePathMappingByIds(Long[] ids) throws Exception;

    /**
     * 删除文件信息
     *
     * @param id 文件主键
     * @return 结果
     */
    int deleteFilePathMappingById(Long id);

    /**
     * 根据 id 批量查询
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

    /**
     * 按文件 ID 列表查询文件详情（带筛选条件 + 文件夹权限过滤）
     * @param filePathMapping 筛选条件（文件名/类型/日期等，和/file/list一致）
     * @param fileIds 要查询的文件 ID 列表
     * @return 符合条件的文件列表
     */
    List<FilePathMapping> selectFileListByFileIds(FilePathMapping filePathMapping, List<Long> fileIds);

    /**
     * 统计近 30 天每日新增素材数量
     * @param startDate 开始日期
     * @param endDate 结束日期
     * @return 日期 - 数量映射
     */
    Map<LocalDate, Long> countDailyIncreaseRecent30Days(LocalDate startDate, LocalDate endDate);

    /**
     * 统计各类型素材数量
     * @return 类型 - 数量映射
     */
    Map<String, Long> countMaterialByType();

    /**
     * 统计 AI 标注状态分布
     * @return 状态 - 数量映射
     */
    Map<String, Long> countMaterialByAnnotationStatus();

    /**
     * 统计本月新增素材数量
     * @return 本月新增素材总数
     */
    long countMaterialIncreaseCurrentMonth();

    /**
     * 统计本月素材上传量前十名（按创建人分组）
     * @return 创建人 - 数量映射列表（按数量降序，最多 10 条）
     */
    List<Map<String, Object>> countTop10MaterialUploadsByUser();

    /**
     * 移动文件（将文件移动到其他文件夹下）
     *
     * @param fileId 文件 ID
     * @param targetFolderId 目标文件夹 ID
     * @return 受影响行数
     * @throws Exception 移动失败时抛出异常
     */
    int moveFile(Long fileId, String targetFolderId) throws Exception;
}
