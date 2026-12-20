import axios from 'axios'

const AMAP_KEY = import.meta.env.VITE_AMAP_KEY

export async function searchLocation(keyword) {
  const url = 'https://restapi.amap.com/v3/place/text'

  const response = await axios.get(url, {
    params: {
      key: AMAP_KEY,
      keywords: keyword
    }
  })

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
  const directions = {
    driving: '/v5/direction/driving',
    taxi: '/v5/direction/driving',
    electric: '/v5/direction/driving',
    transit: '/v3/direction/transit/integrated',
    walking: '/v5/direction/walking',
    cycling: '/v5/direction/bicycling',
    motor: '/v5/direction/motor',
    truck: '/v4/direction/truck'
  }
  if (!Object.hasOwn(directions, mode)) throw new Error('该出行方式尚未接入。')
  const coordinate = spot => `${spot.location.lng},${spot.location.lat}`
  const params = {
    key: AMAP_KEY,
    origin: coordinate(start),
    destination: coordinate(end),
    show_fields: 'cost,polyline'
  }
  if (mode === 'electric') params.cartype = 1
  if (mode === 'truck') Object.assign(params, { size: 2, showpolyline: 1 })
  if (mode === 'transit') {
    const originCity = start.cityname || city
    const destinationCity = end.cityname || city || originCity
    if (!originCity) throw new Error('请先搜索所在城市，再规划公交地铁路线。')
    Object.assign(params, { city: originCity, cityd: destinationCity, extensions: 'all' })
  }

  let data
  try {
    const response = await axios.get(`https://restapi.amap.com${directions[mode]}`, { params, timeout: 15000 })
    data = response.data
  } catch {
    throw new Error('高德路线服务暂时无法连接，请稍后重试。')
  }
  if (mode === 'truck' ? Number(data.errcode) !== 0 : String(data.status) !== '1') {
    throw new Error(`高德未返回路线：${data.info || data.errmsg || '请检查接口权限和配额'}。`)
  }

  const route = mode === 'transit' ? data.route?.transits?.[0] : (data.route?.paths?.[0] ?? data.data?.paths?.[0])
  const segments = route?.segments ?? []
  const busLines = segments.flatMap(segment => segment.bus?.buslines ?? [])
  const steps = mode === 'transit'
    ? segments.flatMap(segment => [...(segment.walking?.steps ?? []), ...(segment.bus?.buslines ?? [])])
    : (route?.steps ?? [])
  const paths = steps.flatMap(step => {
    if (typeof step.polyline !== 'string') return []
    const points = step.polyline.split(';').map(point => point.split(',').map(Number))
      .filter(point => point.length === 2 && point.every(Number.isFinite))
    return points.length > 1 ? [points] : []
  })
  const distance = Number(route?.distance)
  const duration = Number(route?.cost?.duration ?? route?.duration)
  if (!paths.length || !Number.isFinite(distance) || !Number.isFinite(duration)) {
    throw new Error('未找到可绘制的路线，请尝试更换出行方式。')
  }
  return { paths, distance, duration, lines: busLines.map(line => line.name).filter(Boolean).join(' → ') }
}
