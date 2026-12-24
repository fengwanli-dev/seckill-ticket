-- 原子扣减库存：判断够不够 + 扣减，在 Redis 里一步做完。
-- KEYS[1] = stock:ticket:{id}    ARGV[1] = 要扣的数量
-- 返回值：1 = 扣减成功；0 = 库存不足；-1 = key 还没预热（交给调用方走数据库兜底）
local cur = redis.call('GET', KEYS[1])
if not cur then
  return -1
end
local stock = tonumber(cur)
local qty = tonumber(ARGV[1])
if stock < qty then
  return 0
end
redis.call('DECRBY', KEYS[1], qty)
return 1
