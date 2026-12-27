from playwright.sync_api import sync_playwright
with sync_playwright() as p:
 b=p.chromium.launch(channel='chrome')
 t=b.new_page(viewport={'width':360,'height':680})
 rows=['https://ebay.ca/itm/1','https://example.com/info','//duckduckgo.com/l/?uddg=https%3A%2F%2Fclub.org%2Fmanual.pdf','https://club.org/manual.pdf?utm_source=test','https://a.hidden.com/','https://seller.net/','https://ad.net/']+['https://test.org/'+str(i) for i in range(9)]
 html='<input name=q value="80m bazooka">'+''.join(f'<div class="result {"result--ad" if i==6 else ""}"><a class=result__a href="{url}">{"Buy now" if i==5 else "Antenna"}</a></div>' for i,url in enumerate(rows))+'<form><input name=s><input type=submit value=Next></form>'
 t.route('**/*',lambda r:r.fulfill(content_type='text/html',body=html))
 t.goto('https://html.duckduckgo.com/html/?q=test')
 t.evaluate("()=>{"+open('src/main/assets/search.js').read()+"(['hidden.com'],false);}")
 print(t.locator('body').inner_text()[:230])
 assert t.locator('article').count()==8 and '11 shown' in t.inner_text('body')
 assert t.locator('article a').first.get_attribute('href')=='https://club.org/manual.pdf'
 t.get_by_text('2',exact=True).click()
 assert t.locator('article').count()==3 and t.locator('form').count()==1
 t.get_by_text('Include shopping').click()
 assert '13 shown' in t.inner_text('body')
 t.evaluate("window.fsExclude('club.org')")
 assert '12 shown' in t.inner_text('body')
 print('Passed')
 t.get_by_text('Deep Dig').click()
 assert '80m%20bazooka%20filetype%3Apdf' in t.get_by_text('PDFs').get_attribute('href')
 t.get_by_text('One per site').click()
 assert t.locator('article').count()==4
 t.get_by_text('Show all sites and links').click()
 assert t.locator('article').count()==8
