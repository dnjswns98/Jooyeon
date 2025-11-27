"""
게임 주식 종목 데이터
22개 종목의 sector별 분류
"""

# 게임 주식 종목 데이터 (종목코드, 회사명, 섹터)
GAME_STOCKS = [
    # ENERGY
    ('000001', 'SK이노베이션', 'ENERGY'),
    ('000002', '에쓰오일', 'ENERGY'),
    
    # MATERIALS
    ('000101', '포스코홀딩스', 'MATERIALS'),
    ('000102', 'LG화학', 'MATERIALS'),
    
    # INDUSTRIALS
    ('000201', '현대중공업', 'INDUSTRIALS'),
    ('000202', '두산밥캣', 'INDUSTRIALS'),
    
    # CONSUMER_DISCRETIONARY
    ('000301', '현대자동차', 'CONSUMER_DISCRETIONARY'),
    ('000302', '기아', 'CONSUMER_DISCRETIONARY'),
    
    # CONSUMER_STAPLES
    ('000401', 'CJ제일제당', 'CONSUMER_STAPLES'),
    ('000402', '오리온', 'CONSUMER_STAPLES'),
    
    # HEALTH_CARE
    ('000501', '셀트리온', 'HEALTH_CARE'),
    ('000502', '삼성바이오로직스', 'HEALTH_CARE'),
    
    # FINANCIALS
    ('000601', 'KB금융', 'FINANCIALS'),
    ('000602', '신한지주', 'FINANCIALS'),
    
    # INFORMATION_TECHNOLOGY
    ('000701', '삼성전자', 'INFORMATION_TECHNOLOGY'),
    ('000702', 'SK하이닉스', 'INFORMATION_TECHNOLOGY'),
    
    # COMMUNICATION_SERVICES
    ('000801', '카카오', 'COMMUNICATION_SERVICES'),
    ('000802', '네이버', 'COMMUNICATION_SERVICES'),
    
    # UTILITIES
    ('000901', '한국전력', 'UTILITIES'),
    ('000902', '한국가스공사', 'UTILITIES'),
    
    # REAL_ESTATE
    ('001001', 'HDC현대산업개발', 'REAL_ESTATE'),
    ('001002', 'DL이앤씨', 'REAL_ESTATE'),
]

# 섹터별 그룹화
SECTORS = {
    'ENERGY': ['000001', '000002'],
    'MATERIALS': ['000101', '000102'],
    'INDUSTRIALS': ['000201', '000202'],
    'CONSUMER_DISCRETIONARY': ['000301', '000302'],
    'CONSUMER_STAPLES': ['000401', '000402'],
    'HEALTH_CARE': ['000501', '000502'],
    'FINANCIALS': ['000601', '000602'],
    'INFORMATION_TECHNOLOGY': ['000701', '000702'],
    'COMMUNICATION_SERVICES': ['000801', '000802'],
    'UTILITIES': ['000901', '000902'],
    'REAL_ESTATE': ['001001', '001002'],
}

# 종목코드로 회사 정보 조회
STOCK_INFO = {code: (name, sector) for code, name, sector in GAME_STOCKS}

def get_stock_by_sector(sector: str) -> list:
    """섹터별 종목 조회"""
    return [(code, STOCK_INFO[code][0]) for code in SECTORS.get(sector, [])]

def get_stock_info(code: str) -> tuple:
    """종목 정보 조회"""
    return STOCK_INFO.get(code, (None, None))