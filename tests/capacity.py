"""Illustrative daily and 20-day model. Not telemetry."""
for name,n,rounds,fast_seconds in [('normal',6,2,40),('máximo',8,2,40),('estresse',8,10,200)]:
    pairs=n*(n-1)//2
    signals=pairs*rounds*8
    polls=n*((10800-fast_seconds)/6+fast_seconds/1.5)
    beats=360*n
    calls=int(polls+beats+signals+n*(2*rounds+10))
    # Hypothetical backend with a single state document, no cache.
    reads=int(polls+signals+beats)
    writes=signals+beats+8*n
    deletes=signals+2*n
    mbps=(n-1)*(.3+.04)+1-.3
    print(name, 'pares',pairs,'Mbit/s por sentido',round(mbps,2),'GB bidirecionais/dia',round(mbps*2*10800/8000,2))
    for k,v in [('sinais',signals),('consultas',int(polls)),('chamadas',calls),('leituras',reads),('gravações',writes),('exclusões',deletes)]:
        print(k,v,v*20)
    print('Worker %',calls/1000,'CPU a 1 ms (s)',calls/1000,'pico de sinais KiB a 2 KiB/sinal',signals*2)
