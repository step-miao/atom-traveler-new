package com.atomtraveler.mapper;

import com.atomtraveler.domain.SysPermission;
import com.atomtraveler.domain.SysRole;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface SysRoleMapper {

    List<SysRole> findAll();

    SysRole findByCode(@Param("code") String code);

    List<SysPermission> findPermissionsByRoleId(@Param("roleId") Long roleId);
}
