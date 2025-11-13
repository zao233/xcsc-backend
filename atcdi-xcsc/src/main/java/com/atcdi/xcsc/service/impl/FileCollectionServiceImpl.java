package com.atcdi.xcsc.service.impl;

import com.atcdi.common.utils.DateUtils;
import com.atcdi.xcsc.domain.FileCollection;
import com.atcdi.xcsc.domain.FilePathMapping;
import com.atcdi.xcsc.mapper.FileCollectionMapper;
import com.atcdi.xcsc.mapper.FilePathMappingMapper;
import com.atcdi.xcsc.service.IFileCollectionService;
import com.atcdi.xcsc.service.IFilePathMappingService;
import com.atcdi.xcsc.util.AnnotationFileComponent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.atcdi.common.utils.SecurityUtils.getUsername;

/**
 * 文件Service业务层处理
 *
 * @author atcdi
 * @date 2025-09-26
 */
@Service
public class FileCollectionServiceImpl implements IFileCollectionService {
    @Autowired
    private FileCollectionMapper fileCollectionMapper;

    @Override
    public List<FileCollection> selectFileCollectionList(FileCollection fileCollection) {
        return fileCollectionMapper.selectFileCollectionList(fileCollection);
    }

    @Override
    public FileCollection selectFileCollectionById(Long id) {
        return fileCollectionMapper.selectFileCollectionById(id);
    }

    @Override
    public int insertFileCollection(FileCollection fileCollection) {
        fileCollection.setCreateBy(getUsername());
        return fileCollectionMapper.insertFileCollection(fileCollection);
    }

    @Override
    public int updateFileCollection(FileCollection fileCollection) {
        return fileCollectionMapper.updateFileCollection(fileCollection);
    }

    @Override
    public int deleteFileCollection(Long userId,Long fileId) {
        return fileCollectionMapper.deleteFileCollection(userId,fileId);
    }

    @Override
    public int deleteFileCollectionByIds(Long[] ids) {
        return deleteFileCollectionByIds(ids);
    }
}
