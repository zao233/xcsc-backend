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
        if (id == null || hasFolderAccess(id, SecurityUtils.getLoginUser().getUser())) {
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
        if (FolderRoleEnum.getUserFolderRole(user) ==  FolderRoleEnum.SUPER_ADMIN ||
                FolderRoleEnum.getUserFolderRole(user) ==  FolderRoleEnum.STUDIO) {
            return true;
        }

        if (folderId == null || user == null) {
            return false;
        }

        FolderPath folder = selectFolderPathByBizId(folderId);
        if (folder == null) {
            return false;
        }

        return Objects.equals(folder.getCompanyId(), user.getDeptId());
    }
}
