package com.atcdi.xcsc.service.impl;

import com.atcdi.common.core.domain.model.LoginUser;
import com.atcdi.common.utils.SecurityUtils;
import com.atcdi.common.utils.DateUtils;
import com.atcdi.xcsc.domain.FileCollection;
import com.atcdi.xcsc.mapper.FileCollectionMapper;
import com.atcdi.xcsc.service.IFileCollectionService;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.ObjectUtils;

import java.util.List;
import java.util.Objects;

import static com.atcdi.common.utils.SecurityUtils.getUsername;

/**
 * 文件收藏Service业务层处理（修复+完善）
 *
 * @author atcdi
 * @date 2025-09-26
 */
@Service
public class FileCollectionServiceImpl implements IFileCollectionService {
    @Resource
    private FileCollectionMapper fileCollectionMapper;

    // ========== 原有方法保留 + 修复问题 ==========
    @Override
    public List<FileCollection> selectFileCollectionList(FileCollection fileCollection) {
        return fileCollectionMapper.selectFileCollectionList(fileCollection);
    }

    @Override
    public FileCollection selectFileCollectionById(Long id) {
        return fileCollectionMapper.selectFileCollectionById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class) // 新增事务，保证数据一致性
    public int insertFileCollection(FileCollection fileCollection) {
        fileCollection.setCreateBy(getUsername());
        fileCollection.setCreateTime(DateUtils.getNowDate()); // 补全创建时间，贴合项目规范
        return fileCollectionMapper.insertFileCollection(fileCollection);
    }

    @Override
    public int updateFileCollection(FileCollection fileCollection) {
        return fileCollectionMapper.updateFileCollection(fileCollection);
    }

    @Override
    @Transactional(rollbackFor = Exception.class) // 新增事务
    public int deleteFileCollection(Long userId, Long fileId) {
        return fileCollectionMapper.deleteFileCollection(userId, fileId);
    }

    // 修复：递归死循环问题！原有代码return deleteFileCollectionByIds(ids)会无限递归
    @Override
    public int deleteFileCollectionByIds(Long[] ids) {
        return fileCollectionMapper.deleteFileCollectionByIds(ids); // 改为调用Mapper
    }

    // ========== 新增：收藏业务完善（贴合现有代码风格，无重复） ==========
    /**
     * 获取当前登录用户的所有收藏文件ID列表（核心：给后续查文件详情用）
     */
    @Override
    public List<Long> selectCollectFileIdsByCurrentUser() {
        // 获取当前登录用户ID（项目通用方式，和你文件服务的权限逻辑统一）
        LoginUser loginUser = SecurityUtils.getLoginUser();
        if (ObjectUtils.isEmpty(loginUser) || ObjectUtils.isEmpty(loginUser.getUser())) {
            return List.of();
        }
        Long userId = loginUser.getUser().getUserId();
        // 调用Mapper查当前用户的收藏fileId列表（后续给Mapper加这个方法）
        return fileCollectionMapper.selectCollectFileIdsByUserId(userId);
    }

    /**
     * 新增收藏（带幂等性：先判断是否已收藏，避免重复插入）
     * @param fileId 被收藏文件ID
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public int addFileCollect(Long fileId) {
        LoginUser loginUser = SecurityUtils.getLoginUser();
        if (ObjectUtils.isEmpty(loginUser) || ObjectUtils.isEmpty(loginUser.getUser()) || ObjectUtils.isEmpty(fileId)) {
            return 0;
        }
        Long userId = loginUser.getUser().getUserId();
        // 先判断是否已收藏（后续给Mapper加这个方法）
        if (isFileCollected(userId, fileId)) {
            return 1; // 已收藏，返回1表示成功（前端无感知）
        }
        // 封装收藏对象，复用现有insertFileCollection方法
        FileCollection fileCollection = new FileCollection();
        fileCollection.setUserId(userId); // 假设实体有userId字段，按你实际字段名改
        fileCollection.setFileId(fileId); // 假设实体有fileId字段，按你实际字段名改
        fileCollection.setCreateTime(DateUtils.getNowDate());
        fileCollection.setCreateBy(getUsername());
        return this.insertFileCollection(fileCollection);
    }

    /**
     * 判断指定用户是否收藏了指定文件（底层方法，供内部/外部调用）
     */
    @Override
    public boolean isFileCollected(Long userId, Long fileId) {
        if (ObjectUtils.isEmpty(userId) || ObjectUtils.isEmpty(fileId)) {
            return false;
        }
        // 调用Mapper查询数量（后续给Mapper加这个方法）
        Integer count = fileCollectionMapper.selectFileCollectionCount(userId, fileId);
        return Objects.nonNull(count) && count > 0;
    }

    /**
     * 简化调用：判断当前登录用户是否收藏了指定文件（给前端/文件服务调用）
     */
    @Override
    public boolean isFileCollectedByCurrentUser(Long fileId) {
        LoginUser loginUser = SecurityUtils.getLoginUser();
        if (ObjectUtils.isEmpty(loginUser) || ObjectUtils.isEmpty(loginUser.getUser())) {
            return false;
        }
        return isFileCollected(loginUser.getUser().getUserId(), fileId);
    }

    /**
     * 简化调用：当前登录用户取消收藏（无需传userId，更友好）
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public int cancelFileCollectByCurrentUser(Long fileId) {
        LoginUser loginUser = SecurityUtils.getLoginUser();
        if (ObjectUtils.isEmpty(loginUser) || ObjectUtils.isEmpty(loginUser.getUser()) || ObjectUtils.isEmpty(fileId)) {
            return 0;
        }
        // 复用现有deleteFileCollection方法
        return this.deleteFileCollection(loginUser.getUser().getUserId(), fileId);
    }
}