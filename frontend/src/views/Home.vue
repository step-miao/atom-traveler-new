<template>
  <div class="home">
    <router-link to="/mode-select" class="back-btn">
  ← 返回模式选择
</router-link>
    <h1>出行轨迹分析</h1>

    <div class="card-container">

      <router-link to="/location-query" class="link">
        <FunctionCard
          title="地点经纬度查询"
          description="输入地点名称或上传地点文件，查询经纬度信息"
        />
      </router-link>

      <router-link to="/route-detail" class="link">
        <FunctionCard
          title="路线详情查询"
          description="输入起点终点或上传路线文件，查询路线基础信息"
        />
      </router-link>

      <router-link to="/route-plan" class="link">
        <FunctionCard
          title="移动轨迹生成"
          description="根据起终点坐标和出行方式生成移动轨迹"
        />
      </router-link>

      <router-link to="/path-recover" class="link">
        <FunctionCard
          title="时空轨迹重建"
          description="根据起终点与出行时间重建每分钟移动轨迹"
        />
      </router-link>

      <router-link to="/path-complete" class="link">
        <FunctionCard
          title="残缺路径补全"
          description="使用训练好的轨迹模型补全缺失 GPS 采样点，支持单条与批量文件处理"
        />
      </router-link>

      <router-link to="/user-path-analysis" class="link">
        <FunctionCard
          title="用户路径分析"
          description="结合沿途地点与移动特征，分析可能的出行目的和活动意图"
        />
      </router-link>

    </div>
  </div>
</template>

<script setup>
import FunctionCard from '../components/FunctionCard.vue'
</script>

<style scoped>
.home {
  min-height: 100vh;

  background:
    linear-gradient(
      rgba(255,255,255,0.55),
      rgba(255,255,255,0.55)
    ),
    url('../assets/academic-bg.jpg');

  background-size: cover;
  background-position: center;
  background-repeat: no-repeat;
  background-attachment: fixed;

  padding: 40px;
}

h1 {
  text-align: center;
  margin-bottom: 40px;
  color: #1f2937;
}

.card-container {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 20px;
}

.link {
  text-decoration: none;
}
.back-btn {
  position: fixed;
  top: 24px;
  left: 24px;

  display: flex;
  align-items: center;
  gap: 8px;

  padding: 12px 18px;

  background: linear-gradient(135deg, #2563eb, #1d4ed8);
  color: white;

  border-radius: 14px;

  text-decoration: none;
  font-size: 15px;
  font-weight: 600;

  box-shadow: 0 6px 18px rgba(37, 99, 235, 0.25);

  transition: all 0.25s ease;

  z-index: 1000;
}

.back-btn:hover {
  transform: translateY(-2px);
  box-shadow: 0 10px 22px rgba(37, 99, 235, 0.35);

  background: linear-gradient(135deg, #1d4ed8, #1e40af);
}
</style>
