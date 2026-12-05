local key        = KEYS[1]
local capacity   = tonumber(ARGV[1])
local refillRate = tonumber(ARGV[2])

-- use Redis's own clock, so all app instances agree on the time
local t   = redis.call('TIME')
local now = tonumber(t[1]) * 1000 + math.floor(tonumber(t[2]) / 1000)

local data   = redis.call('HMGET', key, 'tokens', 'ts')
local tokens = tonumber(data[1])
local ts     = tonumber(data[2])

-- first request from this client: start with a full bucket
if tokens == nil then
  tokens = capacity
  ts = now
end

-- refill based on the time passed since last request
local elapsed = math.max(0, now - ts) / 1000
tokens = math.min(capacity, tokens + elapsed * refillRate)

local allowed = 0
if tokens >= 1 then
  tokens = tokens - 1
  allowed = 1
end

redis.call('HSET', key, 'tokens', tokens, 'ts', now)
-- delete idle buckets automatically so Redis doesn't fill up
redis.call('EXPIRE', key, math.ceil(capacity / refillRate) * 2)

return allowed