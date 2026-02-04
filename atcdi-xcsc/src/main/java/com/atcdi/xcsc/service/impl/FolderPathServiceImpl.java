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
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import static com.atcdi.xcsc.FolderRoleEnum.getUserFolderRole;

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

//    @Resource
//    private  IFolderPathService folderPathService;

    @Autowired
    private FilePathMappingMapper filePathMappingMapper;

    @Autowired
    private ISysFileService iSysFileService;

    @Override
    public FolderPath selectFolderPathById(Long id) {
        return folderPathMapper.selectFolderPathById(id);
    }

    @Override
    public FolderPath selectFolderPathByBizId(String bizId) {
        return folderPathMapper.selectFolderPathByBizId(bizId);
    }

    @Override
    public List<FolderPath> selectFolderPathList(FolderPath folderPath) {
        // 若有业务场景升级 优化todo
        // 目前查询逻辑只根据pid or bizid
        String id = StringUtils.isEmpty(folderPath.getBizId()) ? folderPath.getPid() : folderPath.getBizId();

        // 1. 新增：id为null直接返回空，前置非空防护（核心修复1）
        if (id == null) {
            return new ArrayList<>();
        }
        // 2. 获取登录用户，非空防护（避免后续getUser()空指针）
        SysUser loginUser = SecurityUtils.getLoginUser().getUser();
        if (loginUser == null) {
            return new ArrayList<>();
        }

        // 3. 根文件夹(pid="0")：先查询所有，再对结果做权限过滤
        if ("0".equals(id)) {
            List<FolderPath> allList = folderPathMapper.selectFolderPathList(folderPath);
            // 超级管理员/工作室直接返回，普通用户过滤结果
            FolderRoleEnum userRole = FolderRoleEnum.getUserFolderRole(loginUser);
            if (FolderRoleEnum.SUPER_ADMIN == userRole || FolderRoleEnum.STUDIO == userRole) {
                return allList;
            }
            // 普通用户过滤：自身deptId=companyId 或 isShare=1（共享文件夹）
            return allList.stream().filter(folder -> {
                if (folder == null) return false;
                boolean companyMatch = Objects.equals(folder.getCompanyId(), loginUser.getDeptId());
                boolean isShare = Objects.equals(folder.getIsShared(), 1);
                return companyMatch || isShare;
            }).collect(Collectors.toList());
        }

        // 4. 子文件夹：先验权，有权限才返回（原有逻辑，无任何修改）
        if (hasFolderAccess(id, loginUser)) {
            return folderPathMapper.selectFolderPathList(folderPath);
        } else {
            // todo 返回错误前端处理
            return new ArrayList<>();
        }
    }

    @Override
    public int insertFolderPath(FolderPath folderPath) {
        if (StringUtils.isBlank(folderPath.getFilePath())) {
            throw new RuntimeException("文件路径不能为空！");
        }
        String uuid = IdUtils.simpleUUID();
        folderPath.setBizId(uuid);
        folderPath.setCreateTime(DateUtils.getNowDate());

        // 默认继承权限，如果没有指定
        if (folderPath.getInheritPerm() == null) {
            folderPath.setInheritPerm(1);
        }

        return folderPathMapper.insertFolderPath(folderPath);
    }

    @Override
    public int updateFolderPath(FolderPath folderPath) {
        folderPath.setUpdateTime(DateUtils.getNowDate());
        return folderPathMapper.updateFolderPath(folderPath);
    }

    @Override
    @Transactional
    public int deleteFolderPathByBizIds(String[] bizIds) {
        // 删除 Minio 文件
        List<String> removePath = filePathMappingMapper.selectMinioPathMappingByFolderIds(bizIds);
        iSysFileService.removeObjects(removePath);
        // 删除文件映射记录
        filePathMappingMapper.deleteFilePathMappingByFolderIds(bizIds);
        // 删除文件夹
        return folderPathMapper.deleteFolderPathByIds(bizIds);
    }

    @Override
    public int deleteFolderPathById(Long id) {
        return folderPathMapper.deleteFolderPathById(id);
    }

    // ==================== 新增字段相关查询实现 ====================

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

    @Override
    public boolean hasFolderAccess(String folderId, SysUser user){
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
        // 文件夹是共享的（isShared=1）
        boolean companyMatch = Objects.equals(folder.getCompanyId(), user.getDeptId());
        boolean isShareFolder = Objects.equals(folder.getIsShared(), 1);
        return companyMatch || isShareFolder;
    }
}
