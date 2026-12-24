import csv
p=r'E:\MangaStack\docs\research\ireader-pageturn-runtime\r2-threshold.csv'
rows=list(csv.reader(open(p)))
print(len(rows)); print(rows[0])
for r in rows[1:]: print(r)