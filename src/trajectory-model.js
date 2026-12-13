import { readFileSync } from 'node:fs'

const model = JSON.parse(readFileSync(new URL('./model/agent3-weights.json', import.meta.url), 'utf8'))
const state = model.state
const EARTH_RADIUS_M = 6371008.8
const SCALE_M = model.position_scale_m
const HIDDEN_SIZE = model.model_config.hidden_size
const MAX_CONTEXT = model.supported_config.context_each_side[1]
const MAX_GAP = model.supported_config.missing_points[1]
const MAX_TOTAL = model.supported_config.max_total_points

function sigmoid(value) {
  if (value >= 0) return 1 / (1 + Math.exp(-value))
  const exp = Math.exp(value)
  return exp / (1 + exp)
}

function project(input, weights, bias, rows, columns) {
  const output = new Float64Array(rows)
  for (let row = 0; row < rows; row += 1) {
    let value = bias[row]
    const offset = row * columns
    for (let column = 0; column < columns; column += 1) value += weights[offset + column] * input[column]
    output[row] = value
  }
  return output
}

function gruLayer(sequence, layerIndex, reverse) {
  const suffix = reverse ? '_reverse' : ''
  const inputWidth = sequence[0].length
  const gateWidth = HIDDEN_SIZE * 3
  const prefix = 'encoder.'
  const weightInput = state[`${prefix}weight_ih_l${layerIndex}${suffix}`]
  const weightHidden = state[`${prefix}weight_hh_l${layerIndex}${suffix}`]
  const biasInput = state[`${prefix}bias_ih_l${layerIndex}${suffix}`]
  const biasHidden = state[`${prefix}bias_hh_l${layerIndex}${suffix}`]
  const output = Array.from({ length: sequence.length }, () => new Float64Array(HIDDEN_SIZE))
  let hidden = new Float64Array(HIDDEN_SIZE)

  for (let step = 0; step < sequence.length; step += 1) {
    const index = reverse ? sequence.length - 1 - step : step
    const inputGates = project(sequence[index], weightInput, biasInput, gateWidth, inputWidth)
    const hiddenGates = project(hidden, weightHidden, biasHidden, gateWidth, HIDDEN_SIZE)
    const next = new Float64Array(HIDDEN_SIZE)
    for (let unit = 0; unit < HIDDEN_SIZE; unit += 1) {
      // PyTorch GRU gate order is reset, update, new.
      const reset = sigmoid(inputGates[unit] + hiddenGates[unit])
      const update = sigmoid(inputGates[HIDDEN_SIZE + unit] + hiddenGates[HIDDEN_SIZE + unit])
      const candidate = Math.tanh(inputGates[HIDDEN_SIZE * 2 + unit] + reset * hiddenGates[HIDDEN_SIZE * 2 + unit])
      next[unit] = (1 - update) * candidate + update * hidden[unit]
    }
    hidden = next
    output[index] = next
  }
  return output
}

function runNetwork(features) {
  let sequence = features
  for (let layer = 0; layer < model.model_config.num_layers; layer += 1) {
    const forward = gruLayer(sequence, layer, false)
    const reverse = gruLayer(sequence, layer, true)
    sequence = forward.map((row, index) => Float64Array.from([...row, ...reverse[index]]))
  }

  const gamma = state['head.0.weight']
  const beta = state['head.0.bias']
  const headWeight = state['head.1.weight']
  const headBias = state['head.1.bias']
  const width = sequence[0].length
  return sequence.map(row => {
    let mean = 0
    for (const value of row) mean += value / width
    let variance = 0
    for (const value of row) variance += ((value - mean) ** 2) / width
    const normalized = new Float64Array(width)
    for (let index = 0; index < width; index += 1) {
      normalized[index] = ((row[index] - mean) / Math.sqrt(variance + 1e-5)) * gamma[index] + beta[index]
    }
    const result = new Float64Array(2)
    for (let output = 0; output < 2; output += 1) {
      let value = headBias[output]
      for (let index = 0; index < width; index += 1) value += headWeight[output * width + index] * normalized[index]
      result[output] = value
    }
    return result
  })
}

function toLocal(point, anchor) {
  const deltaLongitude = ((point.longitude - anchor.longitude + 540) % 360) - 180
  return [
    EARTH_RADIUS_M * deltaLongitude * Math.PI / 180 * Math.cos(anchor.latitude * Math.PI / 180),
    EARTH_RADIUS_M * (point.latitude - anchor.latitude) * Math.PI / 180,
  ]
}

function toWgs84(x, y, anchor) {
  const latitude = anchor.latitude + y / EARTH_RADIUS_M * 180 / Math.PI
  const longitude = anchor.longitude + x / (EARTH_RADIUS_M * Math.cos(anchor.latitude * Math.PI / 180)) * 180 / Math.PI
  return { longitude: ((longitude + 540) % 360) - 180, latitude }
}

function predictGap(left, right, gapLength) {
  if (gapLength < 1 || gapLength > MAX_GAP) throw new Error(`每个连续缺口必须为 1–${MAX_GAP} 个采样点。`)
  if (!left.length && !right.length) throw new Error('缺失点前后都没有有效坐标，模型无法推断。')
  if (left.length + gapLength + right.length > MAX_TOTAL) throw new Error(`模型输入窗口最多 ${MAX_TOTAL} 个采样点。`)

  const anchor = left.length ? left[left.length - 1] : right[0]
  const leftXY = left.map(point => toLocal(point, anchor))
  const rightXY = right.map(point => toLocal(point, anchor))
  let baseline
  if (leftXY.length && rightXY.length) {
    const start = leftXY[leftXY.length - 1]
    const end = rightXY[0]
    baseline = Array.from({ length: gapLength }, (_, index) => {
      const weight = (index + 1) / (gapLength + 1)
      return [start[0] + (end[0] - start[0]) * weight, start[1] + (end[1] - start[1]) * weight]
    })
  } else if (leftXY.length) {
    const previous = leftXY.length > 1 ? leftXY[leftXY.length - 2] : leftXY[0]
    const current = leftXY[leftXY.length - 1]
    const velocity = [current[0] - previous[0], current[1] - previous[1]]
    baseline = Array.from({ length: gapLength }, (_, index) => [
      current[0] + (index + 1) * velocity[0], current[1] + (index + 1) * velocity[1],
    ])
  } else {
    const first = rightXY[0]
    const next = rightXY.length > 1 ? rightXY[1] : first
    const velocity = [next[0] - first[0], next[1] - first[1]]
    baseline = Array.from({ length: gapLength }, (_, index) => [
      first[0] - (gapLength - index) * velocity[0], first[1] - (gapLength - index) * velocity[1],
    ])
  }

  const sequence = [...leftXY, ...baseline, ...rightXY]
  const gapStart = leftXY.length
  const features = sequence.map((xy, index) => {
    const velocity = index > 0 ? [xy[0] - sequence[index - 1][0], xy[1] - sequence[index - 1][1]] : [0, 0]
    return [
      xy[0] / SCALE_M,
      xy[1] / SCALE_M,
      index >= gapStart && index < gapStart + gapLength ? 0 : 1,
      (index - leftXY.length) / 15,
      0,
      velocity[0] / SCALE_M,
      velocity[1] / SCALE_M,
    ]
  })
  const residual = runNetwork(features)
  return baseline.map((xy, index) => toWgs84(
    xy[0] + residual[gapStart + index][0] * SCALE_M,
    xy[1] + residual[gapStart + index][1] * SCALE_M,
    anchor,
  ))
}

export function completeTrajectory(points) {
  if (!Array.isArray(points) || points.length < 1 || points.length > 10000) {
    throw new Error('一条轨迹需要 1–10,000 行采样点。')
  }
  const parsed = points.map((point, index) => {
    const time = typeof point.timestamp === 'string' ? Date.parse(point.timestamp) : Number(point.timestamp)
    const hasLongitude = point.longitude !== '' && point.longitude !== null && point.longitude !== undefined
    const hasLatitude = point.latitude !== '' && point.latitude !== null && point.latitude !== undefined
    if (!Number.isFinite(time)) throw new Error(`第 ${index + 1} 行时间格式无效。`)
    if (hasLongitude !== hasLatitude) throw new Error(`第 ${index + 1} 行经度和纬度必须同时填写或同时留空。`)
    if (!hasLongitude) return { timestamp: time, longitude: null, latitude: null, filled: true }
    const longitude = Number(point.longitude)
    const latitude = Number(point.latitude)
    if (!Number.isFinite(longitude) || longitude < -180 || longitude > 180 || !Number.isFinite(latitude) || latitude < -90 || latitude > 90) {
      throw new Error(`第 ${index + 1} 行经纬度超出有效范围。`)
    }
    return { timestamp: time, longitude, latitude, filled: false }
  })

  for (let index = 1; index < parsed.length; index += 1) {
    if (parsed[index].timestamp - parsed[index - 1].timestamp !== model.supported_config.sampling_interval_seconds * 1000) {
      throw new Error('采样时间必须按升序排列，且相邻行间隔严格为 5 秒。')
    }
  }

  let filledCount = 0
  for (let index = 0; index < parsed.length;) {
    if (!parsed[index].filled) { index += 1; continue }
    const start = index
    while (index < parsed.length && parsed[index].filled) index += 1
    const end = index
    const leftPoints = []
    for (let cursor = start - 1; cursor >= 0 && leftPoints.length < MAX_CONTEXT && !parsed[cursor].filled; cursor -= 1) {
      leftPoints.unshift(parsed[cursor])
    }
    const rightPoints = []
    for (let cursor = end; cursor < parsed.length && rightPoints.length < MAX_CONTEXT && !parsed[cursor].filled; cursor += 1) {
      rightPoints.push(parsed[cursor])
    }
    const predicted = predictGap(leftPoints, rightPoints, end - start)
    predicted.forEach((point, offset) => {
      parsed[start + offset].longitude = point.longitude
      parsed[start + offset].latitude = point.latitude
      filledCount += 1
    })
  }

  return {
    points: parsed.map(point => ({
      timestamp: new Date(point.timestamp).toISOString(),
      longitude: Number(point.longitude.toFixed(7)),
      latitude: Number(point.latitude.toFixed(7)),
      filled: point.filled,
    })),
    filledCount,
    model: model.model_name,
    model_version: model.model_version,
  }
}
