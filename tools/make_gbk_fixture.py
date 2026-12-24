from pathlib import Path
t='第一章 初雪\n窗外的雪落了一夜。\n第二章 归途\n路上没有行人。\n'
p=Path(r'E:\MangaStack\crates\stackview-core\tests\fixtures')
p.mkdir(parents=True, exist_ok=True)
(p/'gbk-sample.txt').write_bytes(t.encode('gbk'))
print(len(t.encode('gbk')), list(t.encode('gbk')[:12]))