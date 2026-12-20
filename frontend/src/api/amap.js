import axios from 'axios'

// 高德 Web 服务调用统一经后端代理：API Key 只保存在服务端，后端同时记录业务与外部服务日志。
export async function searchLocation(keyword) {
  const response = await axios.post('/api/place-search', { keyword })
  return response.data
}

export async function searchDrivingRoute(origin, destination) {
  return searchRoute(origin, destination, 'driving')
}

export async function searchRoute(origin, destination, mode = 'driving') {
  const response = await axios.post('/api/route-plan', { origin, destination, mode })
  return response.data
}

export async function searchTravelLeg(start, end, mode, city) {
  const payload = {
    start: {
      lng: Number(start.location?.lng),
      lat: Number(start.location?.lat),
      cityname: start.cityname || ''
    },
    end: {
      lng: Number(end.location?.lng),
      lat: Number(end.location?.lat),
      cityname: end.cityname || ''
    },
    mode,
    city
  }
  try {
    const response = await axios.post('/api/travel-leg', payload)
    return response.data
  } catch (error) {
    const message = error.response?.data?.message || error.message || '高德路线服务暂时无法连接，请稍后重试。'
    throw new Error(message)
  }
}
