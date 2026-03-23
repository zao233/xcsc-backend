package com.atcdi.xcsc.service;

import com.atcdi.common.core.domain.entity.SysUser;
import com.atcdi.xcsc.domain.FolderPath;

import java.util.List;

/**
 * 文件夹Service接口
 *
 * @author atcdi
 * @date 2025-09-26
 */
public interface IFolderPathService {

    /**
     * 查询文件夹
     *
     * @param id 文件夹主键
     * @return 文件夹
     */
    FolderPath selectFolderPathById(Long id);

    /**
     * 查询文件夹（不做权限控制）
     *
     * @return 匹配的文件夹（无则返回null）
     */
    List<FolderPath> selectFolderPathListWithoutPremission(FolderPath folderPath);

    /**
     * 查询共享文件夹列表（is_shared=1 且 pid!=0）
     */
    List<FolderPath> selectFolderPathListByIsShared();

    /**
     * 修改文件夹共享状态（is_shared）
     *
     * @param id 文件夹主键id
     * @param isShared 是否共享 0/1
     * @return 受影响行数
     */
    int updateFolderIsShared(Integer id, Integer isShared) throws Exception;

    /**
     * 查询文件夹
     *
     * @param bizId 文件夹id
     * @return 文件夹
     */
    FolderPath selectFolderPathByBizId(String bizId);

    /**
     * 查询文件夹列表
     *
     * @param folderPath 文件夹对象，可包含新增字段作为查询条件
     * @return 文件夹集合
     */
    List<FolderPath> selectFolderPathList(FolderPath folderPath);

    /**
     * 新增文件夹
     *
     * @param folderPath 文件夹对象
     * @return 受影响行数
     */
    int insertFolderPath(FolderPath folderPath) throws Exception;

    /**
     * 修改文件夹
     *
     * @param folderPath 文件夹对象
     * @return 受影响行数
     */
    int updateFolderPath(FolderPath folderPath) throws Exception;

    /**
     * 删除文件夹信息（根据ID）
     *
     * @param id 文件夹主键
     * @return 受影响行数
     */
    int deleteFolderPathById(Long id) throws Exception;

    /**
     * 批量删除文件夹（根据bizId集合）
     *
     * @param bizIds 文件夹bizId数组
     * @return 受影响行数
     */
    int deleteFolderPathByBizIds(String[] bizIds) throws Exception;

    // ==================== 新增字段相关查询 ====================

    /**
     * 根据公司ID查询一级文件夹
     *
     * @param companyId 公司ID
     * @return 文件夹列表
     */
    List<FolderPath> selectFolderPathByCompanyId(Long companyId);

    /**
     * 查询权限根文件夹
     *
     * @param isPermissionRoot 是否权限根 1=是
     * @return 文件夹列表
     */
    List<FolderPath> selectPermissionRootFolders(Integer isPermissionRoot);

    /**
     * 查询共享文件夹
     *
     * @param isShared 是否共享 1=是
     * @return 文件夹列表
     */
    List<FolderPath> selectSharedFolders(Integer isShared);

    /**
     * 根据层级查询文件夹
     *
     * @param folderLevel 层级 1=板块, 2=分类
     * @return 文件夹列表
     */
    List<FolderPath> selectFolderByLevel(Integer folderLevel);

    /**
     * 根据父ID查询子文件夹
     *
     * @param pid 父文件夹bizId
     * @return 子文件夹列表
     */
    List<FolderPath> selectChildFoldersByPid(String pid);

    /*
     * 用户对文件夹有访问权限
     */
    boolean hasFolderAccess(String folderId, SysUser user);

    /**
     * 移动文件夹（将源文件夹移动到目标文件夹下）
     *
     * @param id 源文件夹 id
     * @param targetPid 目标文件夹 pid
     * @return 受影响行数
     * @throws Exception 移动失败时抛出异常
     */
    int moveFolder(Integer id, String bizId, String targetPid) throws Exception;
}
