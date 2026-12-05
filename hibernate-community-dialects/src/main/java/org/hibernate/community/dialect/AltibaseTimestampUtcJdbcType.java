package org.hibernate.community.dialect;

import java.sql.CallableStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Calendar;
import java.util.TimeZone;

import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.metamodel.mapping.JdbcMappingContainer;
import org.hibernate.sql.ast.spi.query.expression.Expression;
import org.hibernate.sql.ast.spi.query.expression.SelfRenderingExpression;
import org.hibernate.sql.ast.spi.translation.SqlAstTranslator;
import org.hibernate.sql.spi.SqlAppender;
import org.hibernate.type.descriptor.ValueExtractor;
import org.hibernate.type.descriptor.WrapperOptions;
import org.hibernate.type.descriptor.java.JavaType;
import org.hibernate.type.descriptor.jdbc.BasicExtractor;
import org.hibernate.type.descriptor.jdbc.TimestampUtcAsJdbcTimestampJdbcType;

class AltibaseTimestampUtcJdbcType extends TimestampUtcAsJdbcTimestampJdbcType {
	private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern( "uuuu-MM-dd HH:mm:ss.SSSSSS" );

	// Altibase JDBC 8.1.0.0.3.1 takes the whole seconds from the last buffered
	// row when given a Calendar. Without one, the JVM normalizes times in a
	// daylight saving gap. Project UTC fields as text to avoid both conversions.
	@Override
	public Expression wrapTopLevelSelectionExpression(Expression expression) {
		return new SelfRenderingExpression() {
			@Override
			public void renderToSql(
					SqlAppender appender,
					SqlAstTranslator<?> translator,
					SessionFactoryImplementor sessionFactory
			) {
				appender.append( "to_char(" );
				expression.accept( translator );
				appender.append( ",'YYYY-MM-DD HH24:MI:SS.FF6')" );
			}

			@Override
			public JdbcMappingContainer getExpressionType() {
				return expression.getExpressionType();
			}
		};
	}

	@Override
	public <X> ValueExtractor<X> getExtractor(JavaType<X> javaType) {
		return new BasicExtractor<>( javaType, this ) {
			@Override
			protected X doExtract(ResultSet rs, int index, WrapperOptions options) throws SQLException {
				if ( rs.getMetaData().getColumnType( index ) == Types.VARCHAR ) {
					var value = rs.getString( index );
					return value == null ? null
							: javaType.wrap( LocalDateTime.parse( value, FORMAT ).toInstant( ZoneOffset.UTC ), options );
				}
				// Native SQL can select a DATE directly.
				var timestamp = rs.getTimestamp( index, Calendar.getInstance( TimeZone.getTimeZone( "UTC" ) ) );
				return timestamp == null ? null : javaType.wrap( timestamp.toInstant(), options );
			}

			@Override
			protected X doExtract(CallableStatement statement, int index, WrapperOptions options) throws SQLException {
				var timestamp = statement.getTimestamp( index, Calendar.getInstance( TimeZone.getTimeZone( "UTC" ) ) );
				return timestamp == null ? null : javaType.wrap( timestamp.toInstant(), options );
			}

			@Override
			protected X doExtract(CallableStatement statement, String name, WrapperOptions options) throws SQLException {
				var timestamp = statement.getTimestamp( name, Calendar.getInstance( TimeZone.getTimeZone( "UTC" ) ) );
				return timestamp == null ? null : javaType.wrap( timestamp.toInstant(), options );
			}
		};
	}
}
