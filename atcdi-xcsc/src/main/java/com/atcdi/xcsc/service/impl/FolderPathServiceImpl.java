package com.atcdi.xcsc.service.impl;

import com.atcdi.common.core.domain.entity.SysUser;
import com.atcdi.common.utils.DateUtils;
import com.atcdi.common.utils.SecurityUtils;
import com.atcdi.common.utils.StringUtils;
import com.atcdi.common.utils.uuid.IdUtils;
import com.atcdi.xcsc.FolderRoleEnum;
import com.atcdi.xcsc.domain.FolderPath;
import com.atcdi.xcsc.mapper.FilePathMappingMapper;
import com.atcdi.xcsc.mapper.FolderPathMapper;
import com.atcdi.xcsc.service.IFolderPathService;
import com.atcdi.xcsc.service.ISysFileService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import static com.atcdi.framework.datasource.DynamicDataSourceContextHolder.log;

/**
 * 文件夹Service业务层处理
 *
 * @author atcdi
 * @date 2025-09-26
 */
@Service
public class FolderPathServiceImpl implements IFolderPathService {

    @Autowired
    private FolderPathMapper folderPathMapper;

    @Autowired
    private FilePathMappingMapper filePathMappingMapper;

    @Autowired
    @Lazy
    private ISysFileService iSysFileService;

    @Override
    public FolderPath selectFolderPathById(Long id) {
        return folderPathMapper.selectFolderPathById(id);
    }

    @Override
    public FolderPath selectFolderPathByBizId(String bizId) {
        return folderPathMapper.selectFolderPathByBizId(bizId);
    }

    //查看文件夹（无权限控制）
    @Override
    public List<FolderPath> selectFolderPathListWithoutPremission(FolderPath folderPath) {
        return folderPathMapper.selectFolderPathList(folderPath);
    }

    //查看文件夹
    @Override
    public List<FolderPath> selectFolderPathList(FolderPath folderPath) {
        // 通用查询核心规则：
        // 1. 必须要有bizId/pid（鉴权核心字段）：显式区分场景、划查询范围、做权限校验；
        // 2. 根节点(值为0)：先查全量再按角色过滤；子节点：先鉴权再查询；无核心字段直接拦截，所有场景均支持多字段组合查询。

        // 通用前置1：Domain实体为空，直接返回空（防前端传空，通用防护）
        if (folderPath == null) {
            return new ArrayList<>();
        }
        // 通用前置2：登录用户校验，未登录/用户空直接返回空（统一鉴权入口，通用防护）
        SysUser loginUser = SecurityUtils.getLoginUser().getUser();
        if (loginUser == null) {
            return new ArrayList<>();
        }

        // 提取仅有的鉴权核心字段，保留各自语义，显式区分场景（不提前合并todo，合并前要前端完善）
        String bizId = folderPath.getBizId();
        String pid = folderPath.getPid();

        // 场景1：无鉴权核心字段（bizId/pid都无）→ 直接拦截，避免全局越权查询（无论是否传其他查询字段，均拦截）
        if (StringUtils.isEmpty(bizId) && StringUtils.isEmpty(pid)) {
            return new ArrayList<>();
        }

        // 场景2：显式传bizId（非空）→ 以bizId为核心做鉴权/范围控制，其余查询字段由Domain透传SQL（因为是主键，所以无需考虑pid和其他字段）
        if (StringUtils.isNotEmpty(bizId)) {
            return hasFolderAccess(bizId, loginUser) ? folderPathMapper.selectFolderPathList(folderPath) : new ArrayList<>();
        }

        // 场景3：未传bizId，但显式传pid（非空）→ 以pid为核心做鉴权/范围控制，其余查询字段由Domain透传SQL
        if (StringUtils.isNotEmpty(pid)) {
            // 子场景3-1：pid=0（根文件夹）→ 先查（SQL带所有查询条件），再按角色做权限过滤
            if ("0".equals(pid)) {
                // 透传原始Domain，Mapper/SQL自行处理所有查询字段，Java层不干预
                List<FolderPath> rootList = folderPathMapper.selectFolderPathList(folderPath);
                // 超级管理员/工作室：直接返回（SQL查询后的全量结果）
                FolderRoleEnum userRole = FolderRoleEnum.getUserFolderRole(loginUser);
                if (FolderRoleEnum.SUPER_ADMIN == userRole || FolderRoleEnum.STUDIO == userRole) {
                    return rootList;
                }
                // 普通用户：权限二次过滤（仅针对权限字段，与查询字段无关，通用过滤逻辑）
                return rootList.stream()
                        .filter(Objects::nonNull)
                        .filter(folder -> Objects.equals(folder.getCompanyId(), loginUser.getDeptId())
                                || Objects.equals(folder.getIsShared(), 1))
                        .collect(Collectors.toList());
            }
            // 子场景3-2：pid≠0（子文件夹）→ 先以pid鉴权，鉴权通过则透传Domain查询（SQL带所有查询条件）
            return hasFolderAccess(pid, loginUser) ? folderPathMapper.selectFolderPathList(folderPath) : new ArrayList<>();
        }

        // 兜底
        return new ArrayList<>();
    }

    //新建文件夹
    @Override
    public int insertFolderPath(FolderPath folderPath) throws Exception {
        String username = SecurityUtils.getUsername();
        // 1. 基础参数校验
        if (StringUtils.isBlank(folderPath.getFilePath())) {
            throw new RuntimeException("文件路径不能为空！");
        }
        // 2. 校验父文件夹操作权限（新增文件夹必须在有权限的父文件夹下）
        String pid = folderPath.getPid();
        if (!hasFolderOperatePermission(pid)) {
            log.warn("用户[{}]无父文件夹[{}]的新增文件夹权限，拒绝新增", username, pid);
            throw new Exception("当前文件夹下，您无操作权限");
        }
        // 3. 设置默认值和主键
        String uuid = IdUtils.simpleUUID();
        folderPath.setBizId(uuid);
        folderPath.setCreateTime(DateUtils.getNowDate());
        folderPath.setCreateBy(username); // 补充创建人
        // 获取父文件夹信息，确定当前文件夹的归属单位(不采用当前用户信息，防止管理员进来创建文件夹，文件夹归属就乱套了）
        if ("0".equals(pid)) {
            log.error("用户[{}]尝试新增板块文件夹，拒绝新增", username, pid);
            throw new Exception("不支持创建板块文件夹，请联系管理员");
        }
        FolderPath parentFolder = selectFolderPathByBizId(pid);
        if (parentFolder.getCompanyId() == null) {
            log.error("父文件夹[{}]未配置归属单位，无法新增子文件夹", pid);
            throw new Exception("父文件夹归属单位异常，无法创建子文件夹");
        }
        folderPath.setCompanyId(parentFolder.getCompanyId());

        folderPath.setIsShared(parentFolder.getIsShared());

        // 默认继承权限，如果没有指定
        if (folderPath.getInheritPerm() == null) {
            folderPath.setInheritPerm(1);
        }

        return folderPathMapper.insertFolderPath(folderPath);
    }

    //修改文件夹
    @Override
    public int updateFolderPath(FolderPath folderPath) throws Exception {
        String username = SecurityUtils.getUsername();
        // 1. 校验当前文件夹操作权限
        String bizId = folderPath.getBizId();
        if (!hasFolderOperatePermission(bizId)) {
            log.warn("用户[{}]无文件夹[{}]的修改权限，拒绝修改", username, bizId);
            throw new Exception("当前文件夹下，您无操作权限");
        }
        // 2. 设置更新信息
        folderPath.setUpdateTime(DateUtils.getNowDate());
        folderPath.setUpdateBy(username); // 补充更新人
        return folderPathMapper.updateFolderPath(folderPath);
    }

    @Override
    public List<FolderPath> selectFolderPathListByIsShared() {
        //根据文件名查共享文件夹
//        FolderPath shareFolder = folderPathMapper.selectFolderPathById((long)0);
//        String shareFolderBizId = shareFolder.getBizId();
        String shareFolderName = "共享文件夹";
        return folderPathMapper.selectSharedNotRootFolders(shareFolderName);
    }

    @Override
    public int updateFolderIsShared(Integer id, Integer isShared) throws Exception {
        String username = SecurityUtils.getUsername();
        if (id == null) {
            throw new Exception("id不能为空");
        }
        if (isShared == null || !(isShared == 0 || isShared == 1)) {
            throw new Exception("isShared仅支持0或1");
        }

        SysUser user = SecurityUtils.getLoginUser().getUser();
        FolderRoleEnum userRole = FolderRoleEnum.getUserFolderRole(user);
        if (!(FolderRoleEnum.SUPER_ADMIN == userRole || FolderRoleEnum.STUDIO == userRole)) {
            log.warn("用户[{}]无文件夹共享状态修改权限，拒绝修改", username);
            throw new Exception("仅管理员可修改共享状态");
        }

        FolderPath update = new FolderPath();
        update.setId(id);
        update.setIsShared(isShared);
        update.setUpdateTime(DateUtils.getNowDate());
        update.setUpdateBy(username);
        return folderPathMapper.updateFolderPath(update);
    }
    //根据bizid删除文件夹
    @Override
    @Transactional
    public int deleteFolderPathByBizIds(String[] bizIds) throws Exception {
        String username = SecurityUtils.getUsername();
        // 1. 空值校验
        if (bizIds == null || bizIds.length == 0) {
            return 0;
        }
        // 2. 校验所有文件夹的操作权限
        boolean hasNoOperatePerm = Arrays.stream(bizIds)
                .anyMatch(bizId -> !hasFolderOperatePermission(bizId));
        if (hasNoOperatePerm) {
            log.warn("用户[{}]无部分文件夹的删除权限，拒绝批量删除", username);
            throw new Exception("当前文件夹下，您无操作权限");
        }
        // 3. 执行删除逻辑
        // 删除 Minio 文件
        List<String> removePath = filePathMappingMapper.selectMinioPathMappingByFolderIds(bizIds);
        iSysFileService.removeObjects(removePath);
        // 删除文件映射记录
        filePathMappingMapper.deleteFilePathMappingByFolderIds(bizIds);
        // 删除文件夹
        return folderPathMapper.deleteFolderPathByIds(bizIds);
    }

    //根据id删除文件夹（没用到）
    @Override
    public int deleteFolderPathById(Long id) {
        String username = SecurityUtils.getUsername();
        // 1. 空值校验
        if (id == null || id <= 0) {
            return 0;
        }
        // 2. 通过id查询文件夹bizId
        FolderPath folder = folderPathMapper.selectFolderPathById(id);
        if (folder == null || StringUtils.isEmpty(folder.getBizId())) {
            log.warn("用户[{}]尝试删除不存在的文件夹[{}]，拒绝删除", username, id);
            return 0;
        }
        // 3. 校验操作权限
        if (!hasFolderOperatePermission(folder.getBizId())) {
            log.warn("用户[{}]无文件夹[{}]的删除权限，拒绝删除", username, folder.getBizId());
            return 0;
        }
        // 4. 执行删除
        return folderPathMapper.deleteFolderPathById(id);
    }

    // ==================== 新增字段相关查询实现（没用到）====================
 
    @Override
    public List<FolderPath> selectFolderPathByCompanyId(Long companyId) {
        FolderPath query = new FolderPath();
        query.setCompanyId(companyId);
        query.setFolderLevel(1); // 只查询一级文件夹
        return folderPathMapper.selectFolderPathList(query);
    }

    @Override
    public List<FolderPath> selectPermissionRootFolders(Integer isPermissionRoot) {
        FolderPath query = new FolderPath();
        query.setIsPermissionRoot(isPermissionRoot);
        return folderPathMapper.selectFolderPathList(query);
    }

    @Override
    public List<FolderPath> selectSharedFolders(Integer isShared) {
        FolderPath query = new FolderPath();
        query.setIsShared(isShared);
        return folderPathMapper.selectFolderPathList(query);
    }

    @Override
    public List<FolderPath> selectFolderByLevel(Integer folderLevel) {
        FolderPath query = new FolderPath();
        query.setFolderLevel(folderLevel);
        return folderPathMapper.selectFolderPathList(query);
    }

    @Override
    public List<FolderPath> selectChildFoldersByPid(String pid) {
        FolderPath query = new FolderPath();
        query.setPid(pid);
        return folderPathMapper.selectFolderPathList(query);
    }

    // ==================== 权限控制核心方法 ====================

    /**
     * 判断用户对指定文件夹是否有**查看权限**
     */
    @Override
    public boolean hasFolderAccess(String folderId, SysUser user) {
        //  超级管理员和工作室拥有所有文件夹权限
        FolderRoleEnum userRole = FolderRoleEnum.getUserFolderRole(user);
        if (userRole == FolderRoleEnum.SUPER_ADMIN || userRole == FolderRoleEnum.STUDIO) {
            return true;
        }
        // 基础非空防护
        if (folderId == null || user == null) {
            return false;
        }
        // 查询文件夹信息
        FolderPath folder = selectFolderPathByBizId(folderId);
        if (folder == null) {
            return false;
        }
        // 文件夹是共享的（isShared=1）或所属公司匹配
        boolean companyMatch = Objects.equals(folder.getCompanyId(), user.getDeptId());
        boolean isShareFolder = Objects.equals(folder.getIsShared(), 1);
        return companyMatch || isShareFolder;
    }

    /**
     * 判断用户对指定文件夹是否有**操作权限**（新增/修改/删除）
     * 核心规则：仅超级管理员/STUDIO 或 文件夹所属公司用户 有操作权限（共享文件夹仅可查看，不可操作）
     */
    private boolean hasFolderOperatePermission(String folderBizId) {
        try {
            // 1. 空文件夹ID直接无权限
            if (StringUtils.isEmpty(folderBizId)) {
                // 根文件夹（pid=0）特殊处理：超级管理员/STUDIO 可操作，普通用户不可直接新增根文件夹
                if ("0".equals(folderBizId)) {
                    SysUser user = SecurityUtils.getLoginUser().getUser();
                    FolderRoleEnum userRole = FolderRoleEnum.getUserFolderRole(user);
                    return userRole == FolderRoleEnum.SUPER_ADMIN || userRole == FolderRoleEnum.STUDIO;
                }
                return false;
            }
            // 2. 获取当前登录用户
            SysUser user = SecurityUtils.getLoginUser().getUser();
            if (user == null) {
                return false;
            }
            // 3. 超级管理员/STUDIO 拥有所有操作权限
            FolderRoleEnum userRole = FolderRoleEnum.getUserFolderRole(user);
            if (userRole == FolderRoleEnum.SUPER_ADMIN || userRole == FolderRoleEnum.STUDIO) {
                return true;
            }
            // 4. 查询文件夹详情
            FolderPath folder = selectFolderPathByBizId(folderBizId);
            if (folder == null) {
                log.warn("文件夹[{}]不存在，无操作权限", folderBizId);
                return false;
            }
            // 5. 普通用户：仅文件夹所属公司ID等于用户部门ID时，才有操作权限（共享文件夹不可操作）
            return Objects.equals(folder.getCompanyId(), user.getDeptId());
        } catch (Exception e) {
            log.error("判断文件夹 [{}] 操作权限失败", folderBizId, e);
            return false;
        }
    }

    /**
     * 移动文件夹（将源文件夹移动到目标文件夹下）
     */
    @Override
    public int moveFolder(Integer id, String bizId, String targetPid) throws Exception {
        String username = SecurityUtils.getUsername();
        
        // 1. 参数校验
        if (id == null || id <= 0) {
            throw new Exception("源文件夹 ID 必须大于0");
        }
        if (StringUtils.isEmpty(bizId)) {
            throw new Exception("源文件夹 BizID 不能为空");
        }
        if (StringUtils.isEmpty(targetPid)) {
            throw new Exception("目标文件夹 ID 不能为空");
        }
        
        // 2. 查询源文件夹信息
        FolderPath sourceFolder = selectFolderPathByBizId(bizId);
        if (sourceFolder == null) {
            log.warn("用户 [{}] 尝试移动不存在的文件夹 [{}]，拒绝移动", username, id);
            throw new Exception("源文件夹不存在");
        }
        
        // 3. 校验源文件夹操作权限
            if (!hasFolderOperatePermission(bizId)) {
            log.warn("用户 [{}] 无源文件夹 [{}] 的移动权限，拒绝移动", username, id);
            throw new Exception("您无源文件夹的操作权限");
        }
        
        // 4. 校验目标文件夹操作权限（要在目标位置有新增权限）
        if (!hasFolderOperatePermission(targetPid)) {
            log.warn("用户 [{}] 无目标文件夹 [{}] 的接收权限，拒绝移动", username, targetPid);
            throw new Exception("您无目标文件夹的操作权限");
        }
        
        // 5. 检查目标文件夹是否为共享文件夹（isShared=1）
        FolderPath targetFolder = selectFolderPathByBizId(targetPid);
        if (targetFolder != null && targetFolder.getIsShared() != null && targetFolder.getIsShared() == 1) {
            log.warn("用户 [{}] 尝试将文件夹移动到共享文件夹 [{}]，禁止该操作", username, targetPid);
            throw new Exception("不能将文件夹移动到共享文件夹");
        }
        
        // 6. 检查是否循环嵌套（不能将文件夹移动到其子文件夹下）
        if (isChildFolder(bizId, targetPid)) {
            log.warn("用户 [{}] 尝试将文件夹 [{}] 移动到其子文件夹 [{}] 下，存在循环嵌套风险", username, bizId, targetPid);
            throw new Exception("不能将文件夹移动到其子文件夹下");
        }
        
        // 6. 执行移动操作（更新 pid）
        FolderPath updateFolder = new FolderPath();
        updateFolder.setId(id);
        updateFolder.setBizId(bizId);
        updateFolder.setPid(targetPid);
        updateFolder.setUpdateTime(DateUtils.getNowDate());
        updateFolder.setUpdateBy(username);
        
        return folderPathMapper.updateFolderPath(updateFolder);
    }
    
    /**
     * 检查 targetPid 是否为 sourceBizId 的子文件夹（防止循环嵌套）
     */
    private boolean isChildFolder(String sourceBizId, String targetPid) {
        // 如果目标是根目录，直接返回 false
        if ("0".equals(targetPid)) {
            return false;
        }
        
        // 递归检查 targetPid 是否是 sourceBizId 的子文件夹
        String currentPid = targetPid;
        int maxDepth = 100; // 防止无限递归
        int depth = 0;
        
        while (depth < maxDepth) {
            if (currentPid.equals(sourceBizId)) {
                return true; // 找到循环嵌套
            }
            if ("0".equals(currentPid)) {
                return false; // 已经追溯到根节点
            }
            
            FolderPath targetFolder = selectFolderPathByBizId(currentPid);
            if (targetFolder == null) {
                return false; // 文件夹不存在
            }
            
            currentPid = targetFolder.getPid();
            depth++;
        }
        
        return false; // 超过最大深度，认为不存在循环嵌套
    }
}
