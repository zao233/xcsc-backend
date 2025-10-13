package com.atcdi.xcsc.service.impl;

import com.atcdi.common.utils.DateUtils;
import com.atcdi.common.utils.StringUtils;
import com.atcdi.common.utils.uuid.IdUtils;
import com.atcdi.xcsc.domain.FilePathMapping;
import com.atcdi.xcsc.mapper.FilePathMappingMapper;
import com.atcdi.xcsc.service.IFilePathMappingService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 文件Service业务层处理
 *
 * @author atcdi
 * @date 2025-09-26
 */
@Service
public class FilePathMappingServiceImpl implements IFilePathMappingService {
    @Autowired
    private FilePathMappingMapper filePathMappingMapper;

    /**
     * 查询文件
     *
     * @param id 文件主键
     * @return 文件
     */
    @Override
    public FilePathMapping selectFilePathMappingById(Long id) {
        return filePathMappingMapper.selectFilePathMappingById(id);
    }

    /**
     * 查询文件列表
     *
     * @param FilePathMapping 文件
     * @return 文件
     */
    @Override
    public List<FilePathMapping> selectFilePathMappingList(FilePathMapping FilePathMapping) {
        return filePathMappingMapper.selectFilePathMappingList(FilePathMapping);
    }

    /**
     * 新增文件
     *
     * @param FilePathMapping 文件
     * @return 结果
     */
    @Override
    public int insertFilePathMapping(FilePathMapping FilePathMapping) {
        FilePathMapping.setCreateTime(DateUtils.getNowDate());
        return filePathMappingMapper.insertFilePathMapping(FilePathMapping);
    }

    /**
     * 修改文件
     *
     * @param FilePathMapping 文件
     * @return 结果
     */
    @Override
    public int updateFilePathMapping(FilePathMapping FilePathMapping) {
        FilePathMapping.setUpdateTime(DateUtils.getNowDate());
        return filePathMappingMapper.updateFilePathMapping(FilePathMapping);
    }

    /**
     * 批量删除文件
     *
     * @param ids 需要删除的文件主键
     * @return 结果
     */
    @Override
    public int deleteFilePathMappingByIds(Long[] ids) {
        return filePathMappingMapper.deleteFilePathMappingByIds(ids);
    }

    /**
     * 删除文件信息
     *
     * @param id 文件主键
     * @return 结果
     */
    @Override
    public int deleteFilePathMappingById(Long id) {
        return filePathMappingMapper.deleteFilePathMappingById(id);
    }
}
